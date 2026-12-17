package com.slimadmin.cmpt.service;

import com.slimadmin.cmpt.service.CmptResourceService.ResourceDetail;
import com.slimadmin.cmpt.service.CmptResourceService.ResourceFieldRecord;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 轻量代码生成器服务：复用“数据表管理”已有元数据，生成符合 SlimAdmin 规范的四层后端 + Vue3 前端 + 菜单 SQL
 */
@Service
@RequiredArgsConstructor
public class CmptCodegenService {

    private static final Set<String> BASE_AUDIT_COLUMNS = Set.of(
            "id", "create_by", "update_by", "create_time", "update_time", "deleted"
    );

    private final CmptResourceService resourceService;

    public record CodegenOptions(
            String packageName,
            String moduleName,
            String className,
            String businessName,
            String routePath,
            String permPrefix,
            String author,
            List<String> queryFields,
            List<String> tableFields,
            List<String> formFields
    ) {}

    public record GeneratedFile(
            String fileName,
            String filePath,
            String language,
            String content
    ) {}

    public record CodegenPreviewResult(
            String className,
            String tableName,
            String packageName,
            String moduleName,
            String businessName,
            String routePath,
            String permPrefix,
            List<GeneratedFile> files
    ) {}

    public record CodegenZipFile(String filename, byte[] bytes) {}

    public CodegenPreviewResult preview(String resourceId, CodegenOptions raw) {
        ResourceDetail detail = resourceService.detail(resourceId);
        if (!"TABLE".equalsIgnoreCase(detail.resource().resType())) {
            throw new BusinessException(400, "仅支持基于物理数据表（TABLE）资源生成代码");
        }
        List<ResourceFieldRecord> allFields = detail.fields();
        if (allFields == null || allFields.isEmpty()) {
            throw new BusinessException(400, "该数据表尚未同步字段元数据，请先点击“同步字段”");
        }

        String rawTable = detail.resource().tableName();
        String pureTable = rawTable.contains(".") ? rawTable.substring(rawTable.lastIndexOf('.') + 1) : rawTable;
        String defaultClass = toPascalCase(pureTable);
        String defaultModule = deriveModuleName(pureTable);

        String packageName = sanitizePackage(raw == null ? null : raw.packageName(), "com.slimadmin.biz");
        String moduleName = sanitizeIdent(raw == null ? null : raw.moduleName(), defaultModule);
        String className = sanitizeClassName(raw == null ? null : raw.className(), defaultClass);
        String entityVar = toLowerFirst(className);
        String businessName = (raw != null && raw.businessName() != null && !raw.businessName().isBlank())
                ? raw.businessName().trim()
                : detail.resource().resName();
        String routePath = sanitizeRoutePath(raw == null ? null : raw.routePath(), "/" + moduleName + "/" + toKebabCase(className));
        String permPrefix = sanitizePerm(raw == null ? null : raw.permPrefix(), moduleName + ":" + entityVar.toLowerCase(Locale.ROOT));
        String author = (raw != null && raw.author() != null && !raw.author().isBlank()) ? raw.author().trim() : "SlimAdmin Codegen";

        List<ResourceFieldRecord> bizFields = allFields.stream()
                .filter(f -> !BASE_AUDIT_COLUMNS.contains(f.fieldName().toLowerCase(Locale.ROOT)))
                .toList();
        if (bizFields.isEmpty()) {
            bizFields = allFields;
        }

        Set<String> querySet = toFieldSet(raw == null ? null : raw.queryFields(), pickDefaultQueryFields(bizFields));
        Set<String> tableSet = toFieldSet(raw == null ? null : raw.tableFields(), bizFields.stream().map(ResourceFieldRecord::fieldName).limit(8).toList());
        Set<String> formSet = toFieldSet(raw == null ? null : raw.formFields(), bizFields.stream().map(ResourceFieldRecord::fieldName).toList());

        List<ResourceFieldRecord> queryCols = bizFields.stream().filter(f -> querySet.contains(f.fieldName())).toList();
        List<ResourceFieldRecord> tableCols = bizFields.stream().filter(f -> tableSet.contains(f.fieldName())).toList();
        List<ResourceFieldRecord> formCols = bizFields.stream().filter(f -> formSet.contains(f.fieldName())).toList();
        if (tableCols.isEmpty()) tableCols = bizFields;
        if (formCols.isEmpty()) formCols = bizFields;

        String pkgPath = packageName.replace('.', '/');
        String apiBase = "/" + moduleName + "/" + toKebabCase(className);

        List<GeneratedFile> files = List.of(
                new GeneratedFile(
                        className + "Entity.java",
                        "backend/src/main/java/" + pkgPath + "/domain/" + className + "Entity.java",
                        "java",
                        buildEntityJava(packageName, className, pureTable, businessName, author, bizFields)
                ),
                new GeneratedFile(
                        className + "Mapper.java",
                        "backend/src/main/java/" + pkgPath + "/mapper/" + className + "Mapper.java",
                        "java",
                        buildMapperJava(packageName, className, businessName)
                ),
                new GeneratedFile(
                        className + "Service.java",
                        "backend/src/main/java/" + pkgPath + "/service/" + className + "Service.java",
                        "java",
                        buildServiceJava(packageName, className, entityVar, businessName, bizFields, queryCols, formCols)
                ),
                new GeneratedFile(
                        className + "Controller.java",
                        "backend/src/main/java/" + pkgPath + "/controller/" + className + "Controller.java",
                        "java",
                        buildControllerJava(packageName, className, entityVar, businessName, apiBase, permPrefix, queryCols)
                ),
                new GeneratedFile(
                        entityVar + ".ts",
                        "frontend/src/api/" + moduleName + "/" + entityVar + ".ts",
                        "typescript",
                        buildApiTs(className, entityVar, apiBase, bizFields, queryCols, formCols)
                ),
                new GeneratedFile(
                        className + "ManageView.vue",
                        "frontend/src/views/" + moduleName + "/" + className + "ManageView.vue",
                        "vue",
                        buildManageViewVue(className, entityVar, moduleName, businessName, permPrefix, queryCols, tableCols, formCols)
                ),
                new GeneratedFile(
                        "menu-" + toKebabCase(className) + ".sql",
                        "sql/menu-" + toKebabCase(className) + ".sql",
                        "sql",
                        buildMenuSql(businessName, routePath, permPrefix)
                )
        );

        return new CodegenPreviewResult(
                className,
                pureTable,
                packageName,
                moduleName,
                businessName,
                routePath,
                permPrefix,
                files
        );
    }

    public CodegenZipFile buildZip(String resourceId, CodegenOptions raw) {
        CodegenPreviewResult preview = preview(resourceId, raw);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos, StandardCharsets.UTF_8)) {
            for (GeneratedFile f : preview.files()) {
                zos.putNextEntry(new ZipEntry(f.filePath()));
                zos.write(f.content().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        } catch (IOException e) {
            throw new BusinessException(500, "打包代码生成 ZIP 失败：" + e.getMessage());
        }
        String zipName = "slim-admin-codegen-" + toKebabCase(preview.className()) + ".zip";
        return new CodegenZipFile(zipName, baos.toByteArray());
    }

    private String buildEntityJava(
            String pkg, String className, String tableName, String bizName, String author,
            List<ResourceFieldRecord> fields
    ) {
        boolean needBigDecimal = fields.stream().anyMatch(f -> "DECIMAL".equalsIgnoreCase(f.dataType()));
        boolean needLocalDateTime = fields.stream().anyMatch(f -> "DATE".equalsIgnoreCase(f.dataType()) || "DATETIME".equalsIgnoreCase(f.dataType()));

        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(".domain;\n\n");
        sb.append("import com.baomidou.mybatisplus.annotation.TableName;\n");
        sb.append("import com.slimadmin.framework.domain.BaseEntity;\n");
        sb.append("import lombok.Data;\n");
        sb.append("import lombok.EqualsAndHashCode;\n");
        if (needBigDecimal) sb.append("import java.math.BigDecimal;\n");
        if (needLocalDateTime) sb.append("import java.time.LocalDateTime;\n");
        sb.append("\n/**\n * ").append(bizName).append("实体\n * @author ").append(author).append("\n */\n");
        sb.append("@Data\n@EqualsAndHashCode(callSuper = true)\n@TableName(\"").append(tableName).append("\")\n");
        sb.append("public class ").append(className).append("Entity extends BaseEntity {\n\n");
        for (ResourceFieldRecord f : fields) {
            sb.append("    /** ").append(escapeComment(f.fieldLabel())).append(" */\n");
            sb.append("    private ").append(toJavaType(f.dataType())).append(" ").append(toCamelCase(f.fieldName())).append(";\n");
        }
        sb.append("}\n");
        return sb.toString();
    }

    private String buildMapperJava(String pkg, String className, String bizName) {
        return """
                package %s.mapper;

                import com.baomidou.mybatisplus.core.mapper.BaseMapper;
                import %s.domain.%sEntity;
                import org.apache.ibatis.annotations.Mapper;

                /**
                 * %s Mapper
                 */
                @Mapper
                public interface %sMapper extends BaseMapper<%sEntity> {
                }
                """.formatted(pkg, pkg, className, bizName, className, className);
    }

    private String buildServiceJava(
            String pkg, String className, String entityVar, String bizName,
            List<ResourceFieldRecord> allFields,
            List<ResourceFieldRecord> queryCols,
            List<ResourceFieldRecord> formCols
    ) {
        String mapperField = entityVar + "Mapper";
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(".service;\n\n");
        sb.append("import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;\n");
        sb.append("import com.baomidou.mybatisplus.extension.plugins.pagination.Page;\n");
        sb.append("import com.slimadmin.framework.exception.BusinessException;\n");
        sb.append("import com.slimadmin.framework.web.PageResult;\n");
        sb.append("import ").append(pkg).append(".domain.").append(className).append("Entity;\n");
        sb.append("import ").append(pkg).append(".mapper.").append(className).append("Mapper;\n");
        sb.append("import lombok.RequiredArgsConstructor;\n");
        sb.append("import org.springframework.stereotype.Service;\n");
        sb.append("import org.springframework.transaction.annotation.Transactional;\n\n");
        if (allFields.stream().anyMatch(f -> "DECIMAL".equalsIgnoreCase(f.dataType()))) {
            sb.append("import java.math.BigDecimal;\n");
        }
        if (allFields.stream().anyMatch(f -> "DATE".equalsIgnoreCase(f.dataType()) || "DATETIME".equalsIgnoreCase(f.dataType()))) {
            sb.append("import java.time.LocalDateTime;\n");
        }
        sb.append("import java.time.format.DateTimeFormatter;\n");
        sb.append("import java.util.List;\n\n");

        sb.append("/**\n * ").append(bizName).append("业务服务\n */\n");
        sb.append("@Service\n@RequiredArgsConstructor\npublic class ").append(className).append("Service {\n\n");
        sb.append("    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern(\"yyyy-MM-dd HH:mm:ss\");\n\n");
        sb.append("    private final ").append(className).append("Mapper ").append(mapperField).append(";\n\n");

        // Record DTO
        sb.append("    public record ").append(className).append("Record(\n");
        sb.append("            String id,\n");
        for (ResourceFieldRecord f : allFields) {
            sb.append("            ").append(toJavaType(f.dataType())).append(" ").append(toCamelCase(f.fieldName())).append(",\n");
        }
        sb.append("            String createTime\n    ) {}\n\n");

        // SaveRequest DTO
        sb.append("    public record ").append(className).append("SaveRequest(\n");
        sb.append("            String id");
        for (ResourceFieldRecord f : formCols) {
            sb.append(",\n            ").append(toJavaType(f.dataType())).append(" ").append(toCamelCase(f.fieldName()));
        }
        sb.append("\n    ) {}\n\n");

        // Page query
        sb.append("    public PageResult<").append(className).append("Record> page(\n");
        for (ResourceFieldRecord f : queryCols) {
            sb.append("            ").append(toJavaType(f.dataType())).append(" ").append(toCamelCase(f.fieldName())).append(",\n");
        }
        sb.append("            long pageNum,\n            long pageSize\n    ) {\n");
        sb.append("        LambdaQueryWrapper<").append(className).append("Entity> qw = new LambdaQueryWrapper<>();\n");
        for (ResourceFieldRecord f : queryCols) {
            String prop = toCamelCase(f.fieldName());
            String getter = className + "Entity::get" + toUpperFirst(prop);
            if ("STRING".equalsIgnoreCase(f.dataType())) {
                sb.append("        if (").append(prop).append(" != null && !").append(prop).append(".isBlank()) {\n");
                sb.append("            qw.like(").append(getter).append(", ").append(prop).append(".trim());\n");
                sb.append("        }\n");
            } else {
                sb.append("        if (").append(prop).append(" != null) {\n");
                sb.append("            qw.eq(").append(getter).append(", ").append(prop).append(");\n");
                sb.append("        }\n");
            }
        }
        sb.append("        qw.orderByDesc(").append(className).append("Entity::getCreateTime);\n");
        sb.append("        Page<").append(className).append("Entity> page = ").append(mapperField)
                .append(".selectPage(new Page<>(pageNum, pageSize), qw);\n");
        sb.append("        List<").append(className).append("Record> records = page.getRecords().stream().map(this::toRecord).toList();\n");
        sb.append("        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);\n");
        sb.append("    }\n\n");

        // Save
        sb.append("    @Transactional(rollbackFor = Exception.class)\n");
        sb.append("    public ").append(className).append("Record save(").append(className).append("SaveRequest req) {\n");
        sb.append("        ").append(className).append("Entity entity = new ").append(className).append("Entity();\n");
        sb.append("        copyFields(req, entity);\n");
        sb.append("        ").append(mapperField).append(".insert(entity);\n");
        sb.append("        return toRecord(entity);\n");
        sb.append("    }\n\n");

        // Update
        sb.append("    @Transactional(rollbackFor = Exception.class)\n");
        sb.append("    public ").append(className).append("Record update(").append(className).append("SaveRequest req) {\n");
        sb.append("        if (req.id() == null || req.id().isBlank()) {\n");
        sb.append("            throw new BusinessException(400, \"记录 ID 不能为空\");\n");
        sb.append("        }\n");
        sb.append("        ").append(className).append("Entity existing = ").append(mapperField).append(".selectById(req.id());\n");
        sb.append("        if (existing == null) {\n");
        sb.append("            throw new BusinessException(404, \"记录不存在\");\n");
        sb.append("        }\n");
        sb.append("        copyFields(req, existing);\n");
        sb.append("        ").append(mapperField).append(".updateById(existing);\n");
        sb.append("        return toRecord(existing);\n");
        sb.append("    }\n\n");

        // Delete
        sb.append("    @Transactional(rollbackFor = Exception.class)\n");
        sb.append("    public void delete(String id) {\n");
        sb.append("        if (").append(mapperField).append(".deleteById(id) == 0) {\n");
        sb.append("            throw new BusinessException(404, \"记录不存在或已删除\");\n");
        sb.append("        }\n");
        sb.append("    }\n\n");

        // Helpers
        sb.append("    private void copyFields(").append(className).append("SaveRequest req, ").append(className).append("Entity entity) {\n");
        for (ResourceFieldRecord f : formCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("        if (req.").append(prop).append("() != null) entity.set").append(toUpperFirst(prop))
                    .append("(req.").append(prop).append("());\n");
        }
        sb.append("    }\n\n");

        sb.append("    private ").append(className).append("Record toRecord(").append(className).append("Entity e) {\n");
        sb.append("        return new ").append(className).append("Record(\n");
        sb.append("                e.getId(),\n");
        for (ResourceFieldRecord f : allFields) {
            String prop = toCamelCase(f.fieldName());
            sb.append("                e.get").append(toUpperFirst(prop)).append("(),\n");
        }
        sb.append("                e.getCreateTime() == null ? \"\" : e.getCreateTime().format(DT_FMT)\n");
        sb.append("        );\n    }\n}\n");
        return sb.toString();
    }

    private String buildControllerJava(
            String pkg, String className, String entityVar, String bizName,
            String apiBase, String permPrefix, List<ResourceFieldRecord> queryCols
    ) {
        String serviceField = entityVar + "Service";
        StringBuilder sb = new StringBuilder();
        sb.append("package ").append(pkg).append(".controller;\n\n");
        sb.append("import cn.dev33.satoken.annotation.SaCheckPermission;\n");
        sb.append("import com.slimadmin.framework.log.OperLog;\n");
        sb.append("import com.slimadmin.framework.web.PageResult;\n");
        sb.append("import com.slimadmin.framework.web.R;\n");
        sb.append("import ").append(pkg).append(".service.").append(className).append("Service;\n");
        sb.append("import ").append(pkg).append(".service.").append(className).append("Service.").append(className).append("Record;\n");
        sb.append("import ").append(pkg).append(".service.").append(className).append("Service.").append(className).append("SaveRequest;\n");
        sb.append("import io.swagger.v3.oas.annotations.Operation;\n");
        sb.append("import io.swagger.v3.oas.annotations.tags.Tag;\n");
        sb.append("import jakarta.validation.Valid;\n");
        sb.append("import lombok.RequiredArgsConstructor;\n");
        sb.append("import org.springframework.web.bind.annotation.*;\n\n");
        if (queryCols.stream().anyMatch(f -> "DECIMAL".equalsIgnoreCase(f.dataType()))) {
            sb.append("import java.math.BigDecimal;\n");
        }
        if (queryCols.stream().anyMatch(f -> "DATE".equalsIgnoreCase(f.dataType()) || "DATETIME".equalsIgnoreCase(f.dataType()))) {
            sb.append("import java.time.LocalDateTime;\n");
        }

        sb.append("@Tag(name = \"").append(bizName).append("\")\n");
        sb.append("@RestController\n@RequestMapping(\"").append(apiBase).append("\")\n");
        sb.append("@RequiredArgsConstructor\npublic class ").append(className).append("Controller {\n\n");
        sb.append("    private final ").append(className).append("Service ").append(serviceField).append(";\n\n");

        sb.append("    @Operation(summary = \"分页查询").append(bizName).append("\")\n");
        sb.append("    @SaCheckPermission(\"").append(permPrefix).append(":list\")\n");
        sb.append("    @GetMapping(\"/page\")\n");
        sb.append("    public R<PageResult<").append(className).append("Record>> page(\n");
        for (ResourceFieldRecord f : queryCols) {
            sb.append("            @RequestParam(required = false) ").append(toJavaType(f.dataType())).append(" ")
                    .append(toCamelCase(f.fieldName())).append(",\n");
        }
        sb.append("            @RequestParam(defaultValue = \"1\") long pageNum,\n");
        sb.append("            @RequestParam(defaultValue = \"20\") long pageSize\n    ) {\n");
        sb.append("        return R.ok(").append(serviceField).append(".page(");
        for (ResourceFieldRecord f : queryCols) {
            sb.append(toCamelCase(f.fieldName())).append(", ");
        }
        sb.append("pageNum, pageSize));\n    }\n\n");

        sb.append("    @Operation(summary = \"新增").append(bizName).append("\")\n");
        sb.append("    @SaCheckPermission(\"").append(permPrefix).append(":add\")\n");
        sb.append("    @OperLog(module = \"").append(bizName).append("\", action = \"新增\")\n");
        sb.append("    @PostMapping(\"/save\")\n");
        sb.append("    public R<").append(className).append("Record> save(@Valid @RequestBody ").append(className).append("SaveRequest req) {\n");
        sb.append("        return R.ok(\"新增成功\", ").append(serviceField).append(".save(req));\n    }\n\n");

        sb.append("    @Operation(summary = \"编辑").append(bizName).append("\")\n");
        sb.append("    @SaCheckPermission(\"").append(permPrefix).append(":edit\")\n");
        sb.append("    @OperLog(module = \"").append(bizName).append("\", action = \"编辑\")\n");
        sb.append("    @PutMapping(\"/update\")\n");
        sb.append("    public R<").append(className).append("Record> update(@Valid @RequestBody ").append(className).append("SaveRequest req) {\n");
        sb.append("        return R.ok(\"保存成功\", ").append(serviceField).append(".update(req));\n    }\n\n");

        sb.append("    @Operation(summary = \"删除").append(bizName).append("\")\n");
        sb.append("    @SaCheckPermission(\"").append(permPrefix).append(":delete\")\n");
        sb.append("    @OperLog(module = \"").append(bizName).append("\", action = \"删除\")\n");
        sb.append("    @DeleteMapping(\"/{id}\")\n");
        sb.append("    public R<Void> delete(@PathVariable String id) {\n");
        sb.append("        ").append(serviceField).append(".delete(id);\n");
        sb.append("        return R.ok(\"删除成功\", null);\n    }\n}\n");
        return sb.toString();
    }

    private String buildApiTs(
            String className, String entityVar, String apiBase,
            List<ResourceFieldRecord> allFields,
            List<ResourceFieldRecord> queryCols,
            List<ResourceFieldRecord> formCols
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("import { http } from '../http'\n");
        sb.append("import type { PageResult } from './types'\n\n");

        sb.append("export interface ").append(className).append("Record {\n");
        sb.append("  id: string\n");
        for (ResourceFieldRecord f : allFields) {
            sb.append("  ").append(toCamelCase(f.fieldName())).append("?: ").append(toTsType(f.dataType())).append("\n");
        }
        sb.append("  createTime?: string\n}\n\n");

        sb.append("export interface ").append(className).append("SavePayload {\n");
        sb.append("  id?: string\n");
        for (ResourceFieldRecord f : formCols) {
            sb.append("  ").append(toCamelCase(f.fieldName())).append("?: ").append(toTsType(f.dataType())).append("\n");
        }
        sb.append("}\n\n");

        sb.append("export async function fetch").append(className).append("Page(params: {\n");
        for (ResourceFieldRecord f : queryCols) {
            sb.append("  ").append(toCamelCase(f.fieldName())).append("?: ").append(toTsType(f.dataType())).append("\n");
        }
        sb.append("  pageNum?: number\n  pageSize?: number\n}): Promise<PageResult<").append(className).append("Record>> {\n");
        sb.append("  const res = await http.get('").append(apiBase).append("/page', { params })\n");
        sb.append("  return res.data.data\n}\n\n");

        sb.append("export async function save").append(className).append("Api(payload: ").append(className).append("SavePayload): Promise<").append(className).append("Record> {\n");
        sb.append("  const res = await http.post('").append(apiBase).append("/save', payload)\n");
        sb.append("  return res.data.data\n}\n\n");

        sb.append("export async function update").append(className).append("Api(payload: ").append(className).append("SavePayload): Promise<").append(className).append("Record> {\n");
        sb.append("  const res = await http.put('").append(apiBase).append("/update', payload)\n");
        sb.append("  return res.data.data\n}\n\n");

        sb.append("export async function delete").append(className).append("Api(id: string): Promise<void> {\n");
        sb.append("  await http.delete(`").append(apiBase).append("/${id}`)\n}\n");
        return sb.toString();
    }

    private String buildManageViewVue(
            String className, String entityVar, String moduleName, String bizName, String permPrefix,
            List<ResourceFieldRecord> queryCols,
            List<ResourceFieldRecord> tableCols,
            List<ResourceFieldRecord> formCols
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("<script setup lang=\"ts\">\n");
        sb.append("import { onMounted, reactive, ref } from 'vue'\n");
        sb.append("import { ElMessage } from 'element-plus'\n");
        sb.append("import {\n");
        sb.append("  delete").append(className).append("Api,\n");
        sb.append("  fetch").append(className).append("Page,\n");
        sb.append("  save").append(className).append("Api,\n");
        sb.append("  update").append(className).append("Api,\n");
        sb.append("  type ").append(className).append("Record\n");
        sb.append("} from '@/api/").append(moduleName).append("/").append(entityVar).append("'\n");
        sb.append("import SlimPageShell from '@/components/common/SlimPageShell.vue'\n");
        sb.append("import type { TableColumnOption } from '@/components/common/SlimTableToolbar.vue'\n");
        sb.append("import { useTablePage } from '@/composables/useTablePage'\n\n");

        sb.append("const TABLE_COLUMNS: TableColumnOption[] = [\n");
        for (int i = 0; i < tableCols.size(); i++) {
            ResourceFieldRecord f = tableCols.get(i);
            String prop = toCamelCase(f.fieldName());
            sb.append("  { key: '").append(prop).append("', label: '").append(escapeJs(f.fieldLabel())).append("'")
                    .append(i == 0 ? ", locked: true" : "").append(" },\n");
        }
        sb.append("  { key: 'createTime', label: '创建时间' }\n]\n\n");

        sb.append("const { list, total, loading, query, pageNum, pageSize, loadTable, handleSearch, resetQuery, confirmDelete } =\n");
        sb.append("  useTablePage({\n    defaultQuery: () => ({\n");
        for (ResourceFieldRecord f : queryCols) {
            sb.append("      ").append(toCamelCase(f.fieldName())).append(": '',\n");
        }
        sb.append("    }),\n    fetcher: (q) => fetch").append(className).append("Page({\n");
        for (ResourceFieldRecord f : queryCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("      ").append(prop).append(": q.").append(prop).append(" || undefined,\n");
        }
        sb.append("      pageNum: q.pageNum,\n      pageSize: q.pageSize\n    }),\n");
        sb.append("    errorText: '加载").append(escapeJs(bizName)).append("失败'\n  })\n\n");

        sb.append("const drawerVisible = ref(false)\nconst isEdit = ref(false)\nconst saving = ref(false)\n");
        sb.append("const form = reactive<Record<string, unknown>>({\n  id: '',\n");
        for (ResourceFieldRecord f : formCols) {
            sb.append("  ").append(toCamelCase(f.fieldName())).append(": ").append(defaultTsVal(f.dataType())).append(",\n");
        }
        sb.append("})\n\n");

        sb.append("function openCreate() {\n  isEdit.value = false\n  form.id = ''\n");
        for (ResourceFieldRecord f : formCols) {
            sb.append("  form.").append(toCamelCase(f.fieldName())).append(" = ").append(defaultTsVal(f.dataType())).append("\n");
        }
        sb.append("  drawerVisible.value = true\n}\n\n");

        sb.append("function openEdit(row: ").append(className).append("Record) {\n  isEdit.value = true\n  form.id = row.id\n");
        for (ResourceFieldRecord f : formCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("  form.").append(prop).append(" = row.").append(prop).append(" ?? ").append(defaultTsVal(f.dataType())).append("\n");
        }
        sb.append("  drawerVisible.value = true\n}\n\n");

        sb.append("async function handleSave() {\n  saving.value = true\n  try {\n");
        sb.append("    if (isEdit.value) {\n      await update").append(className).append("Api(form)\n");
        sb.append("      ElMessage.success('保存成功')\n    } else {\n");
        sb.append("      await save").append(className).append("Api(form)\n");
        sb.append("      ElMessage.success('新增成功')\n    }\n");
        sb.append("    drawerVisible.value = false\n    await loadTable()\n");
        sb.append("  } catch (err: unknown) {\n    ElMessage.error(err instanceof Error ? err.message : '操作失败')\n");
        sb.append("  } finally {\n    saving.value = false\n  }\n}\n\n");

        sb.append("function handleDelete(row: ").append(className).append("Record) {\n");
        sb.append("  confirmDelete('确认删除当前记录吗？', () => delete").append(className).append("Api(row.id))\n}\n\n");
        sb.append("onMounted(() => loadTable())\n</script>\n\n");

        sb.append("<template>\n  <SlimPageShell\n    title=\"").append(escapeJs(bizName)).append("\"\n");
        sb.append("    :total=\"total\"\n    show-pager\n    v-model:page-num=\"pageNum\"\n    v-model:page-size=\"pageSize\"\n");
        sb.append("    :columns=\"TABLE_COLUMNS\"\n    storage-key=\"").append(moduleName).append("-").append(toKebabCase(className)).append("\"\n");
        sb.append("    :refreshing=\"loading\"\n    @page-change=\"loadTable\"\n    @refresh=\"loadTable\"\n  >\n");
        sb.append("    <template #filter>\n");
        for (ResourceFieldRecord f : queryCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("      <el-input v-model=\"query.").append(prop).append("\" placeholder=\"")
                    .append(escapeJs(f.fieldLabel())).append("...\" clearable style=\"width: 180px\" @keyup.enter=\"handleSearch\" />\n");
        }
        sb.append("      <el-button type=\"primary\" @click=\"handleSearch\">查询</el-button>\n");
        sb.append("      <el-button @click=\"resetQuery\">重置</el-button>\n    </template>\n\n");
        sb.append("    <template #toolbar>\n");
        sb.append("      <el-button v-perm=\"'").append(permPrefix).append(":add'\" type=\"primary\" @click=\"openCreate\">+ 新增</el-button>\n");
        sb.append("    </template>\n\n");
        sb.append("    <template #default=\"{ tableSize, isColVisible }\">\n");
        sb.append("      <el-table v-loading=\"loading\" :data=\"list\" :size=\"tableSize\" height=\"100%\" stripe>\n");
        for (ResourceFieldRecord f : tableCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("        <el-table-column v-if=\"isColVisible('").append(prop).append("')\" prop=\"")
                    .append(prop).append("\" label=\"").append(escapeJs(f.fieldLabel())).append("\" min-width=\"130\" show-overflow-tooltip />\n");
        }
        sb.append("        <el-table-column v-if=\"isColVisible('createTime')\" prop=\"createTime\" label=\"创建时间\" width=\"170\" />\n");
        sb.append("        <el-table-column label=\"操作\" width=\"140\" fixed=\"right\">\n");
        sb.append("          <template #default=\"{ row }\">\n");
        sb.append("            <el-button v-perm=\"'").append(permPrefix).append(":edit'\" link type=\"primary\" @click=\"openEdit(row)\">编辑</el-button>\n");
        sb.append("            <el-button v-perm=\"'").append(permPrefix).append(":delete'\" link type=\"danger\" @click=\"handleDelete(row)\">删除</el-button>\n");
        sb.append("          </template>\n        </el-table-column>\n      </el-table>\n    </template>\n  </SlimPageShell>\n\n");

        sb.append("  <el-drawer v-model=\"drawerVisible\" :title=\"isEdit ? '编辑").append(escapeJs(bizName))
                .append("' : '新增").append(escapeJs(bizName)).append("'\" size=\"460px\">\n");
        sb.append("    <el-form label-position=\"top\">\n");
        for (ResourceFieldRecord f : formCols) {
            String prop = toCamelCase(f.fieldName());
            sb.append("      <el-form-item label=\"").append(escapeJs(f.fieldLabel())).append("\">\n");
            if ("BOOLEAN".equalsIgnoreCase(f.dataType())) {
                sb.append("        <el-switch v-model=\"form.").append(prop).append("\" />\n");
            } else if ("INTEGER".equalsIgnoreCase(f.dataType()) || "DECIMAL".equalsIgnoreCase(f.dataType())) {
                sb.append("        <el-input-number v-model=\"form.").append(prop).append("\" style=\"width: 100%\" />\n");
            } else {
                sb.append("        <el-input v-model=\"form.").append(prop).append("\" placeholder=\"请输入").append(escapeJs(f.fieldLabel())).append("\" />\n");
            }
            sb.append("      </el-form-item>\n");
        }
        sb.append("    </el-form>\n    <template #footer>\n");
        sb.append("      <el-button @click=\"drawerVisible = false\">取消</el-button>\n");
        sb.append("      <el-button type=\"primary\" :loading=\"saving\" @click=\"handleSave\">保存</el-button>\n");
        sb.append("    </template>\n  </el-drawer>\n</template>\n");
        return sb.toString();
    }

    private String buildMenuSql(String bizName, String routePath, String permPrefix) {
        String baseId = String.valueOf(9000 + Math.abs(permPrefix.hashCode() % 900));
        return """
                -- %s 菜单与按钮权限初始化 SQL（请根据实际父目录 ID 调整 parent_id）
                SET search_path TO slim_admin;

                INSERT INTO slim_admin.sys_menu (
                    id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, module_code
                ) VALUES
                    ('%s',  '0',  'C', '%s',     '%s', 'Grid', '%s:list',   50, TRUE, FALSE, 'admin'),
                    ('%s1', '%s', 'F', '%s新增', '',   '',     '%s:add',     1, TRUE, FALSE, 'admin'),
                    ('%s2', '%s', 'F', '%s编辑', '',   '',     '%s:edit',    2, TRUE, FALSE, 'admin'),
                    ('%s3', '%s', 'F', '%s删除', '',   '',     '%s:delete',  3, TRUE, FALSE, 'admin')
                ON CONFLICT (id) DO NOTHING;
                """.formatted(
                bizName,
                baseId, bizName, routePath, permPrefix,
                baseId, baseId, bizName, permPrefix,
                baseId, baseId, bizName, permPrefix,
                baseId, baseId, bizName, permPrefix
        );
    }

    private List<String> pickDefaultQueryFields(List<ResourceFieldRecord> fields) {
        List<String> out = new ArrayList<>();
        for (ResourceFieldRecord f : fields) {
            if ("STRING".equalsIgnoreCase(f.dataType())) {
                out.add(f.fieldName());
                if (out.size() >= 2) break;
            }
        }
        if (out.isEmpty() && !fields.isEmpty()) out.add(fields.get(0).fieldName());
        return out;
    }

    private Set<String> toFieldSet(List<String> custom, List<String> defaults) {
        if (custom != null && !custom.isEmpty()) return new LinkedHashSet<>(custom);
        return new LinkedHashSet<>(defaults);
    }

    private String toJavaType(String dataType) {
        if (dataType == null) return "String";
        return switch (dataType.toUpperCase(Locale.ROOT)) {
            case "INTEGER", "INT" -> "Integer";
            case "BIGINT", "LONG" -> "Long";
            case "DECIMAL", "NUMBER" -> "BigDecimal";
            case "BOOLEAN", "BOOL" -> "Boolean";
            case "DATE", "DATETIME", "TIMESTAMP" -> "LocalDateTime";
            default -> "String";
        };
    }

    private String toTsType(String dataType) {
        if (dataType == null) return "string";
        return switch (dataType.toUpperCase(Locale.ROOT)) {
            case "INTEGER", "INT", "BIGINT", "LONG", "DECIMAL", "NUMBER" -> "number";
            case "BOOLEAN", "BOOL" -> "boolean";
            default -> "string";
        };
    }

    private String defaultTsVal(String dataType) {
        return switch (toTsType(dataType)) {
            case "number" -> "0";
            case "boolean" -> "false";
            default -> "''";
        };
    }

    private String deriveModuleName(String tableName) {
        int idx = tableName.indexOf('_');
        if (idx > 0 && idx < 12) {
            return sanitizeIdent(tableName.substring(0, idx), "biz");
        }
        return "biz";
    }

    private String sanitizePackage(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().replaceAll("[^a-zA-Z0-9_.]", "");
        return clean.isBlank() ? fallback : clean;
    }

    private String sanitizeIdent(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return clean.isBlank() ? fallback : clean;
    }

    private String sanitizeClassName(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().replaceAll("[^a-zA-Z0-9]", "");
        return clean.isBlank() ? fallback : toUpperFirst(clean);
    }

    private String sanitizeRoutePath(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().replaceAll("[^a-zA-Z0-9/_-]", "");
        if (clean.isBlank()) return fallback;
        return clean.startsWith("/") ? clean : "/" + clean;
    }

    private String sanitizePerm(String raw, String fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String clean = raw.trim().replaceAll("[^a-zA-Z0-9:_-]", "");
        return clean.isBlank() ? fallback : clean;
    }

    private String toPascalCase(String s) {
        String[] parts = s.toLowerCase(Locale.ROOT).split("[^a-z0-9]+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (!p.isEmpty()) sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.isEmpty() ? "BizEntity" : sb.toString();
    }

    private String toCamelCase(String s) {
        String p = toPascalCase(s);
        return toLowerFirst(p);
    }

    private String toLowerFirst(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }

    private String toUpperFirst(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private String toKebabCase(String pascal) {
        return pascal.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
    }

    private String escapeComment(String s) {
        return s == null ? "" : s.replace("*/", "* /").trim();
    }

    private String escapeJs(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("'", "\\'").replace("\"", "\\\"");
    }
}
