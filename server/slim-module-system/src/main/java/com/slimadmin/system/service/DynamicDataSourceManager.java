package com.slimadmin.system.service;

import com.slimadmin.framework.crypto.SecretCryptoUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.Types;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 动态多数据源连接池管理 + SQL 安全校验与方言适配服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DynamicDataSourceManager {

    public static final String DEFAULT_DS_ID = "DEFAULT";
    private static final int DEFAULT_QUERY_TIMEOUT_SECONDS = 10;

    private static final Pattern IDENT_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");
    private static final Pattern TABLE_IDENT_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*(\\.[a-zA-Z_][a-zA-Z0-9_]*)?$");
    private static final Pattern FORBIDDEN_SQL_PATTERN = Pattern.compile(
            "(?i)\\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|GRANT|REVOKE|MERGE|COPY|REPLACE|EXEC|EXECUTE|CALL|SET\\s+ROLE|DO)\\b"
    );
    private static final Pattern FORBIDDEN_FUNC_PATTERN = Pattern.compile(
            "(?i)\\b(pg_read_file|pg_read_binary_file|pg_ls_dir|pg_stat_file|pg_terminate_backend|pg_cancel_backend|pg_reload_conf|pg_rotate_logfile|pg_sleep|lo_import|lo_export|lo_get|lo_put|dblink|dblink_exec|dblink_connect|query_to_xml|set_config|current_setting|load_file|into\\s+outfile|into\\s+dumpfile)\\b"
    );
    private static final Pattern DOLLAR_QUOTE_PATTERN = Pattern.compile("\\$[a-zA-Z0-9_]*\\$");
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("#\\{\\s*([a-zA-Z0-9_.]+)\\s*}");
    private static final List<String> FORBIDDEN_JDBC_PARAMS = List.of(
            "socketfactory", "loggerfile", "loggerlevel", "allowloadlocalinfile", "allowurlinlocalinfile",
            "autodeserialize", "queryinterceptors", "statementinterceptors", "detectcustomcollations",
            "serverrsapublickeyfile", "sslrootcert", "sslkey", "sslfactory", "authenticationplugin",
            "init", "script", "allowmultiqueries"
    );

    private final DataSource primaryDataSource;
    private final ObjectProvider<DatasourceConfigLookup> datasourceLookupProvider;

    private final Map<String, HikariDataSource> externalPools = new ConcurrentHashMap<>();

    public record DatasourceConfig(
            String id,
            String dsCode,
            String dsName,
            String dbType,
            String jdbcUrl,
            String schemaName,
            String username,
            String password,
            Boolean isDefault,
            Boolean disabled
    ) {}

    public interface DatasourceConfigLookup {
        DatasourceConfig findById(String id);
    }

    private DatasourceConfig findDatasourceConfig(String id) {
        DatasourceConfigLookup lookup = datasourceLookupProvider.getIfAvailable();
        return lookup == null ? null : lookup.findById(id);
    }

    public record DsMeta(
            String dsId,
            String dbType,
            String schemaName,
            DataSource dataSource,
            NamedParameterJdbcTemplate jdbcTemplate
    ) {}

    public record ConnectionSpec(
            String dsId,
            String dbType,
            String jdbcUrl,
            String host,
            int port,
            String database,
            String schemaName,
            String username,
            String password
    ) {}

    public record ConnectionTestResult(
            boolean ok,
            String dbProduct,
            String dbVersion,
            long costMs,
            String message
    ) {}

    public record BoundSql(String sql, MapSqlParameterSource params) {}

    public DsMeta resolve(String dsId) {
        String id = (dsId == null || dsId.isBlank()) ? DEFAULT_DS_ID : dsId.trim();
        DatasourceConfig entity = findDatasourceConfig(id);
        if (DEFAULT_DS_ID.equalsIgnoreCase(id) || (entity != null && Boolean.TRUE.equals(entity.isDefault()))) {
            String schema = (entity != null && entity.schemaName() != null && !entity.schemaName().isBlank())
                    ? entity.schemaName().trim()
                    : "slim_admin";
            String dbType = (entity != null && entity.dbType() != null && !entity.dbType().isBlank())
                    ? entity.dbType().trim().toUpperCase(Locale.ROOT)
                    : "POSTGRESQL";
            return new DsMeta(DEFAULT_DS_ID, dbType, schema, primaryDataSource, buildJdbcTemplate(primaryDataSource));
        }
        if (entity == null) {
            throw new BusinessException("数据源不存在：" + id);
        }
        if (Boolean.TRUE.equals(entity.disabled())) {
            throw new BusinessException("数据源已停用：" + entity.dsName());
        }
        HikariDataSource pool = externalPools.computeIfAbsent(entity.id(), k -> buildHikariPool(entity));
        String dbType = entity.dbType() == null ? "POSTGRESQL" : entity.dbType().trim().toUpperCase(Locale.ROOT);
        String schema = entity.schemaName() == null ? "" : entity.schemaName().trim();
        return new DsMeta(entity.id(), dbType, schema, pool, buildJdbcTemplate(pool));
    }

    /**
     * 解析数据源底层直连参数（供嵌入式 Debezium 等跨库日志流采集器使用）
     */
    public ConnectionSpec resolveConnectionSpec(String dsId) {
        String id = (dsId == null || dsId.isBlank()) ? DEFAULT_DS_ID : dsId.trim();
        DatasourceConfig entity = findDatasourceConfig(id);
        String jdbcUrl;
        String username;
        String password;
        String dbType;
        String schema;

        if (DEFAULT_DS_ID.equalsIgnoreCase(id) || (entity != null && Boolean.TRUE.equals(entity.isDefault()))) {
            if (primaryDataSource instanceof HikariDataSource hikari) {
                jdbcUrl = hikari.getJdbcUrl();
                username = hikari.getUsername();
                password = hikari.getPassword();
            } else {
                throw new BusinessException("主数据源不支持直连参数解析");
            }
            dbType = (entity != null && entity.dbType() != null && !entity.dbType().isBlank())
                    ? entity.dbType().trim().toUpperCase(Locale.ROOT)
                    : "POSTGRESQL";
            schema = (entity != null && entity.schemaName() != null && !entity.schemaName().isBlank())
                    ? entity.schemaName().trim()
                    : "slim_admin";
        } else {
            if (entity == null) {
                throw new BusinessException("数据源不存在：" + id);
            }
            if (Boolean.TRUE.equals(entity.disabled())) {
                throw new BusinessException("数据源已停用：" + entity.dsName());
            }
            jdbcUrl = entity.jdbcUrl();
            username = entity.username() == null ? "" : entity.username().trim();
            password = SecretCryptoUtil.decrypt(entity.password());
            dbType = entity.dbType() == null ? "POSTGRESQL" : entity.dbType().trim().toUpperCase(Locale.ROOT);
            schema = entity.schemaName() == null ? "" : entity.schemaName().trim();
        }

        ParsedJdbc parsed = parseJdbcUrl(jdbcUrl, dbType);
        return new ConnectionSpec(
                id,
                dbType,
                jdbcUrl,
                parsed.host(),
                parsed.port(),
                parsed.database(),
                schema.isEmpty() ? parsed.database() : schema,
                username == null ? "" : username,
                password == null ? "" : password
        );
    }

    private record ParsedJdbc(String host, int port, String database) {}

    private ParsedJdbc parseJdbcUrl(String jdbcUrl, String dbType) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            throw new BusinessException("JDBC 地址为空，无法建立 CDC 直连");
        }
        String stripped = jdbcUrl.trim();
        int idx = stripped.indexOf("://");
        if (idx < 0) {
            throw new BusinessException("无法解析 JDBC 地址：" + jdbcUrl);
        }
        String rest = stripped.substring(idx + 3);
        int queryIdx = rest.indexOf('?');
        if (queryIdx >= 0) {
            rest = rest.substring(0, queryIdx);
        }
        int slashIdx = rest.indexOf('/');
        String hostPort = slashIdx >= 0 ? rest.substring(0, slashIdx) : rest;
        String dbName = slashIdx >= 0 ? rest.substring(slashIdx + 1) : "";
        int colonIdx = hostPort.lastIndexOf(':');
        String host = colonIdx >= 0 ? hostPort.substring(0, colonIdx) : hostPort;
        int defaultPort = "MYSQL".equalsIgnoreCase(dbType) ? 3306 : 5432;
        int port = defaultPort;
        if (colonIdx >= 0) {
            try {
                port = Integer.parseInt(hostPort.substring(colonIdx + 1));
            } catch (NumberFormatException ignored) {
            }
        }
        return new ParsedJdbc(host, port, dbName);
    }

    private NamedParameterJdbcTemplate buildJdbcTemplate(DataSource ds) {
        JdbcTemplate jt = new JdbcTemplate(ds);
        jt.setQueryTimeout(DEFAULT_QUERY_TIMEOUT_SECONDS);
        return new NamedParameterJdbcTemplate(jt);
    }

    public String validateJdbcUrl(String dbType, String jdbcUrl) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) {
            throw new BusinessException("请填写 JDBC 连接地址");
        }
        String url = jdbcUrl.trim();
        if (url.chars().anyMatch(ch -> Character.isWhitespace(ch) || Character.isISOControl(ch))) {
            throw new BusinessException("JDBC 连接地址包含非法空白或控制字符");
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("jdbc:postgresql://") && !lower.startsWith("jdbc:mysql://")) {
            throw new BusinessException("仅支持 jdbc:postgresql:// 或 jdbc:mysql:// 协议连接");
        }
        if ("MYSQL".equalsIgnoreCase(dbType) && !lower.startsWith("jdbc:mysql://")) {
            throw new BusinessException("数据库类型与 JDBC 协议不匹配");
        }
        if ("POSTGRESQL".equalsIgnoreCase(dbType) && !lower.startsWith("jdbc:postgresql://")) {
            throw new BusinessException("数据库类型与 JDBC 协议不匹配");
        }
        for (String bad : FORBIDDEN_JDBC_PARAMS) {
            if (lower.contains(bad)) {
                throw new BusinessException("JDBC 连接地址包含受限制参数：" + bad);
            }
        }
        return url;
    }

    public void evict(String dsId) {
        if (dsId == null || dsId.isBlank()) {
            return;
        }
        HikariDataSource removed = externalPools.remove(dsId.trim());
        if (removed != null && !removed.isClosed()) {
            try {
                removed.close();
            } catch (Exception e) {
                log.warn("关闭外部数据源连接池异常: dsId={}", dsId, e);
            }
        }
    }

    @PreDestroy
    public void shutdown() {
        for (String id : externalPools.keySet()) {
            evict(id);
        }
    }

    public ConnectionTestResult testConnection(String dsId, String dbType, String jdbcUrl, String username, String password) {
        long start = System.currentTimeMillis();
        try {
            if (DEFAULT_DS_ID.equalsIgnoreCase(dsId) || "builtin://primary".equalsIgnoreCase(jdbcUrl)) {
                try (Connection conn = primaryDataSource.getConnection()) {
                    DatabaseMetaData meta = conn.getMetaData();
                    return new ConnectionTestResult(true, meta.getDatabaseProductName(), meta.getDatabaseProductVersion(),
                            System.currentTimeMillis() - start, "连接成功");
                }
            }
            String actualUrl = jdbcUrl;
            String actualUser = username;
            String actualPwd = password;
            String actualType = dbType;
            if (dsId != null && !dsId.isBlank()) {
                DatasourceConfig existed = findDatasourceConfig(dsId.trim());
                if (existed != null) {
                    if (actualUrl == null || actualUrl.isBlank()) actualUrl = existed.jdbcUrl();
                    if (actualUser == null || actualUser.isBlank()) actualUser = existed.username();
                    if (actualPwd == null || actualPwd.isBlank()) actualPwd = SecretCryptoUtil.decrypt(existed.password());
                    if (actualType == null || actualType.isBlank()) actualType = existed.dbType();
                }
            }
            actualUrl = validateJdbcUrl(actualType, actualUrl);
            loadDriver(actualType, actualUrl);
            DriverManager.setLoginTimeout(8);
            try (Connection conn = DriverManager.getConnection(actualUrl, actualUser == null ? "" : actualUser.trim(), actualPwd == null ? "" : actualPwd)) {
                DatabaseMetaData meta = conn.getMetaData();
                return new ConnectionTestResult(true, meta.getDatabaseProductName(), meta.getDatabaseProductVersion(),
                        System.currentTimeMillis() - start, "连接成功");
            }
        } catch (Exception e) {
            return new ConnectionTestResult(false, "", "", System.currentTimeMillis() - start,
                    e.getMessage() == null ? "连接失败" : e.getMessage());
        }
    }

    private HikariDataSource buildHikariPool(DatasourceConfig entity) {
        String safeUrl = validateJdbcUrl(entity.dbType(), entity.jdbcUrl());
        String driver = resolveDriverClass(entity.dbType(), safeUrl);
        HikariConfig cfg = new HikariConfig();
        cfg.setPoolName("SlimAdminExtPool-" + entity.dsCode());
        cfg.setJdbcUrl(safeUrl);
        cfg.setUsername(entity.username() == null ? "" : entity.username().trim());
        cfg.setPassword(SecretCryptoUtil.decrypt(entity.password()));
        cfg.setReadOnly(true);
        if (driver != null && !driver.isBlank()) {
            cfg.setDriverClassName(driver);
        }
        cfg.setMaximumPoolSize(5);
        cfg.setMinimumIdle(1);
        cfg.setConnectionTimeout(8000);
        cfg.setIdleTimeout(300000);
        cfg.setMaxLifetime(600000);
        return new HikariDataSource(cfg);
    }

    private void loadDriver(String dbType, String jdbcUrl) {
        String driver = resolveDriverClass(dbType, jdbcUrl);
        if (driver != null && !driver.isBlank()) {
            try {
                Class.forName(driver);
            } catch (ClassNotFoundException e) {
                throw new BusinessException("当前服务端未安装数据库驱动：" + driver);
            }
        }
    }

    public String resolveDriverClass(String dbType, String jdbcUrl) {
        String type = dbType == null ? "" : dbType.trim().toUpperCase(Locale.ROOT);
        String url = jdbcUrl == null ? "" : jdbcUrl.trim().toLowerCase(Locale.ROOT);
        if ("MYSQL".equals(type) || url.startsWith("jdbc:mysql:")) {
            return "com.mysql.cj.jdbc.Driver";
        }
        if ("POSTGRESQL".equals(type) || url.startsWith("jdbc:postgresql:")) {
            return "org.postgresql.Driver";
        }
        return "";
    }

    /**
     * 校验 SQL 仅允许单条只读 SELECT / WITH 查询语句
     */
    public String validateReadOnlySql(String rawSql) {
        if (rawSql == null || rawSql.isBlank()) {
            throw new BusinessException("SQL 脚本不能为空");
        }
        String cleaned = rawSql.trim();
        while (cleaned.endsWith(";")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        // 移除块注释和单行注释后做安全检查
        String uncommented = cleaned
                .replaceAll("/\\*[\\s\\S]*?\\*/", " ")
                .replaceAll("--[^\\r\\n]*", " ")
                .trim();
        if (uncommented.isEmpty()) {
            throw new BusinessException("SQL 脚本不能为空");
        }
        String upper = uncommented.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("SELECT ") && !upper.startsWith("SELECT\n") && !upper.startsWith("SELECT\t")
                && !upper.startsWith("WITH ") && !upper.startsWith("WITH\n") && !upper.startsWith("WITH\t")) {
            throw new BusinessException("仅允许只读 SELECT 或 WITH 查询语句");
        }
        // 禁止美元引号绕过
        if (DOLLAR_QUOTE_PATTERN.matcher(uncommented).find()) {
            throw new BusinessException("SQL 脚本不允许使用美元引号语法");
        }
        // 禁止包含多语句分号（排除单引号字符串内的分号）
        String withoutStrings = uncommented.replaceAll("'([^']|'')*'", "''");
        if (withoutStrings.contains(";")) {
            throw new BusinessException("不允许执行多条 SQL 语句");
        }
        if (FORBIDDEN_SQL_PATTERN.matcher(withoutStrings).find()) {
            throw new BusinessException("检测到非只读 SQL 关键字，已拒绝执行");
        }
        if (FORBIDDEN_FUNC_PATTERN.matcher(withoutStrings).find()) {
            throw new BusinessException("检测到受限数据库系统函数，已拒绝执行");
        }
        // AST 解析二次校验：确保为单条合法 SELECT 语句
        String sqlForParse = PLACEHOLDER_PATTERN.matcher(uncommented).replaceAll(":_ph_");
        try {
            Statement stmt = CCJSqlParserUtil.parse(sqlForParse);
            if (!(stmt instanceof Select)) {
                throw new BusinessException("仅允许只读 SELECT 查询语句");
            }
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            log.debug("JSqlParser 解析跳过（可能含特定方言语法），已通过词法只读校验: {}", e.getMessage());
        }
        return cleaned;
    }

    /**
     * 将 SQL 中的 #{user.xxx} / #{params.xxx} 转换为安全的 NamedParameter 绑定参数
     */
    public BoundSql bindSqlTemplate(String sql, Map<String, Object> context) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(sql);
        StringBuilder sb = new StringBuilder();
        int idx = 0;
        while (matcher.find()) {
            String key = matcher.group(1);
            String paramName = "_ctx_" + (idx++);
            Object val = context == null ? null : context.get(key);
            params.addValue(paramName, val);
            matcher.appendReplacement(sb, ":" + paramName);
        }
        matcher.appendTail(sb);
        return new BoundSql(sb.toString(), params);
    }

    public String validateIdentifier(String ident, String label) {
        if (ident == null || !IDENT_PATTERN.matcher(ident.trim()).matches()) {
            throw new BusinessException("非法" + label + "标识：" + ident);
        }
        return ident.trim();
    }

    public String validateTableName(String tableName) {
        if (tableName == null || !TABLE_IDENT_PATTERN.matcher(tableName.trim()).matches()) {
            throw new BusinessException("非法表名：" + tableName);
        }
        return tableName.trim();
    }

    public String quoteIdent(String dbType, String ident) {
        String safe = validateIdentifier(ident, "字段");
        if ("MYSQL".equalsIgnoreCase(dbType)) {
            return "`" + safe + "`";
        }
        return "\"" + safe + "\"";
    }

    public String quoteQualifiedTable(String dbType, String schemaName, String tableName) {
        String safeTable = validateTableName(tableName);
        if (safeTable.contains(".")) {
            String[] parts = safeTable.split("\\.");
            return quoteIdent(dbType, parts[0]) + "." + quoteIdent(dbType, parts[1]);
        }
        if (schemaName != null && !schemaName.isBlank()) {
            return quoteIdent(dbType, schemaName) + "." + quoteIdent(dbType, safeTable);
        }
        return quoteIdent(dbType, safeTable);
    }

    public String mapJdbcToDataType(int jdbcType, String typeName) {
        String tn = typeName == null ? "" : typeName.toUpperCase(Locale.ROOT);
        if (jdbcType == Types.BOOLEAN || jdbcType == Types.BIT || tn.contains("BOOL")) {
            return "BOOLEAN";
        }
        if (jdbcType == Types.DATE || "DATE".equals(tn)) {
            return "DATE";
        }
        if (jdbcType == Types.TIMESTAMP || jdbcType == Types.TIMESTAMP_WITH_TIMEZONE
                || tn.contains("TIMESTAMP") || tn.contains("DATETIME")) {
            return "DATETIME";
        }
        if (jdbcType == Types.INTEGER || jdbcType == Types.BIGINT || jdbcType == Types.SMALLINT
                || jdbcType == Types.TINYINT || jdbcType == Types.NUMERIC || jdbcType == Types.DECIMAL
                || jdbcType == Types.FLOAT || jdbcType == Types.DOUBLE || jdbcType == Types.REAL
                || tn.contains("INT") || tn.contains("DECIMAL") || tn.contains("NUMERIC") || tn.contains("FLOAT") || tn.contains("DOUBLE")) {
            return "NUMBER";
        }
        return "STRING";
    }
}
