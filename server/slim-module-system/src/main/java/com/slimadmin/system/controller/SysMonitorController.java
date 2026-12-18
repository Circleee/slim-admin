package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.framework.web.R;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.io.File;
import java.io.IOException;
import java.lang.management.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 服务运行监控接口（CPU / 内存 / JVM / 线程与 GC / 磁盘 / 数据库连接池 / 在线会话）
 */
@Tag(name = "服务运行监控")
@RestController
@RequestMapping("/sys/monitor")
@RequiredArgsConstructor
public class SysMonitorController {

    private final DataSource dataSource;
    private final Environment environment;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Path LINUX_MEMINFO_PATH = Path.of("/proc/meminfo");
    private static final Path CGROUP_V2_DIR = Path.of("/sys/fs/cgroup");
    private static final Path CGROUP_V1_MEMORY_DIR = Path.of("/sys/fs/cgroup/memory");

    public record CpuInfo(
            int processors,
            double systemUsage,
            double processUsage,
            double loadAverage
    ) {}

    public record SystemMemoryInfo(
            double totalGb,
            double usedGb,
            double freeGb,
            double usagePercent
    ) {}

    public record JvmInfo(
            double heapUsedMb,
            double heapCommittedMb,
            double heapMaxMb,
            double heapUsagePercent,
            double nonHeapUsedMb,
            double nonHeapCommittedMb,
            String javaVersion,
            String vmName,
            String vmVendor,
            String startTime,
            long uptimeMs,
            String uptimeText,
            int threadCount,
            int daemonThreadCount,
            int peakThreadCount,
            long gcCount,
            long gcTimeMs
    ) {}

    public record ServerInfo(
            String hostName,
            String hostIp,
            String osName,
            String osVersion,
            String osArch,
            String workDir,
            String activeProfiles,
            String serverTime,
            int onlineSessionCount
    ) {}

    public record PoolInfo(
            String poolName,
            int activeConnections,
            int idleConnections,
            int totalConnections,
            int threadsAwaiting,
            int maxPoolSize,
            int minIdle,
            double usagePercent
    ) {}

    public record DiskInfo(
            String path,
            double totalGb,
            double usedGb,
            double freeGb,
            double usagePercent
    ) {}

    public record ServerMonitorSnapshot(
            CpuInfo cpu,
            SystemMemoryInfo memory,
            JvmInfo jvm,
            ServerInfo server,
            PoolInfo pool,
            List<DiskInfo> disks
    ) {}

    @Operation(summary = "获取服务运行实时监控快照")
    @SaCheckPermission("sys:monitor:view")
    @GetMapping("/server")
    public R<ServerMonitorSnapshot> serverSnapshot() {
        return R.ok(new ServerMonitorSnapshot(
                collectCpu(),
                collectSystemMemory(),
                collectJvm(),
                collectServer(),
                collectPool(),
                collectDisks()
        ));
    }

    private CpuInfo collectCpu() {
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        int processors = Runtime.getRuntime().availableProcessors();
        double sysUsage = -1;
        double procUsage = -1;
        if (osBean instanceof com.sun.management.OperatingSystemMXBean sunOs) {
            double sysLoad = sunOs.getCpuLoad();
            if (sysLoad >= 0) {
                sysUsage = round1(Math.min(100.0, sysLoad * 100.0));
            }
            double procLoad = sunOs.getProcessCpuLoad();
            if (procLoad >= 0) {
                procUsage = round1(Math.min(100.0, procLoad * 100.0));
            }
        }
        double loadAvg = osBean.getSystemLoadAverage();
        return new CpuInfo(
                processors,
                sysUsage,
                procUsage,
                loadAvg >= 0 ? round2(loadAvg) : -1
        );
    }

    private SystemMemoryInfo collectSystemMemory() {
        String osName = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (osName.contains("linux")) {
            SystemMemoryInfo linuxMem = readLinuxMemory(LINUX_MEMINFO_PATH, CGROUP_V2_DIR, CGROUP_V1_MEMORY_DIR);
            if (linuxMem != null) {
                return linuxMem;
            }
        }
        OperatingSystemMXBean osBean = ManagementFactory.getOperatingSystemMXBean();
        long total = 0;
        long free = 0;
        if (osBean instanceof com.sun.management.OperatingSystemMXBean sunOs) {
            total = Math.max(0, sunOs.getTotalMemorySize());
            free = Math.max(0, sunOs.getFreeMemorySize());
        }
        long used = Math.max(0, total - free);
        return buildMemoryInfo(total, used);
    }

    /**
     * Linux / Docker 环境内存采集：
     * 1. 若容器设置了有限的 cgroup v2/v1 内存上限，按容器限额与真实工作集（扣除可回收文件缓存，与 docker stats 同口径）计算；
     * 2. 否则按 /proc/meminfo 的 MemTotal 与 MemAvailable（与 free -h 同口径）计算，避免把可回收 Page Cache 误算为已用内存。
     */
    static SystemMemoryInfo readLinuxMemory(Path meminfoPath, Path cgroupV2Dir, Path cgroupV1MemoryDir) {
        long[] hostMem = parseProcMeminfo(meminfoPath);
        long hostTotal = hostMem != null ? hostMem[0] : 0L;

        SystemMemoryInfo cgroupV2 = readCgroupV2Memory(cgroupV2Dir, hostTotal);
        if (cgroupV2 != null) {
            return cgroupV2;
        }
        SystemMemoryInfo cgroupV1 = readCgroupV1Memory(cgroupV1MemoryDir, hostTotal);
        if (cgroupV1 != null) {
            return cgroupV1;
        }
        if (hostMem != null) {
            long total = hostMem[0];
            long available = Math.min(total, Math.max(0L, hostMem[1]));
            return buildMemoryInfo(total, Math.max(0L, total - available));
        }
        return null;
    }

    private static SystemMemoryInfo readCgroupV2Memory(Path cgroupDir, long hostTotal) {
        if (cgroupDir == null) {
            return null;
        }
        Path maxPath = cgroupDir.resolve("memory.max");
        Path currentPath = cgroupDir.resolve("memory.current");
        if (!Files.isReadable(maxPath) || !Files.isReadable(currentPath)) {
            return null;
        }
        String maxRaw = readTrimmed(maxPath);
        if (maxRaw == null || "max".equalsIgnoreCase(maxRaw)) {
            return null;
        }
        long limit = parsePositiveLong(maxRaw);
        if (limit <= 0L || (hostTotal > 0L && limit >= hostTotal)) {
            return null;
        }
        long current = parseNonNegativeLong(readTrimmed(currentPath));
        if (current < 0L) {
            return null;
        }
        long inactiveFile = Math.max(0L, parseStatValue(cgroupDir.resolve("memory.stat"), "inactive_file"));
        long used = Math.min(limit, Math.max(0L, current - inactiveFile));
        return buildMemoryInfo(limit, used);
    }

    private static SystemMemoryInfo readCgroupV1Memory(Path cgroupMemoryDir, long hostTotal) {
        if (cgroupMemoryDir == null) {
            return null;
        }
        Path limitPath = cgroupMemoryDir.resolve("memory.limit_in_bytes");
        Path usagePath = cgroupMemoryDir.resolve("memory.usage_in_bytes");
        if (!Files.isReadable(limitPath) || !Files.isReadable(usagePath)) {
            return null;
        }
        long limit = parsePositiveLong(readTrimmed(limitPath));
        if (limit <= 0L || hostTotal <= 0L || limit >= hostTotal) {
            return null;
        }
        long usage = parseNonNegativeLong(readTrimmed(usagePath));
        if (usage < 0L) {
            return null;
        }
        Path statPath = cgroupMemoryDir.resolve("memory.stat");
        long reclaimable = parseStatValue(statPath, "total_inactive_file");
        if (reclaimable < 0L) {
            reclaimable = Math.max(0L, parseStatValue(statPath, "cache"));
        }
        long used = Math.min(limit, Math.max(0L, usage - reclaimable));
        return buildMemoryInfo(limit, used);
    }

    private static long[] parseProcMeminfo(Path meminfoPath) {
        if (meminfoPath == null || !Files.isReadable(meminfoPath)) {
            return null;
        }
        try {
            long memTotal = -1L;
            long memAvailable = -1L;
            long memFree = 0L;
            long buffers = 0L;
            long cached = 0L;
            for (String line : Files.readAllLines(meminfoPath, StandardCharsets.UTF_8)) {
                if (line.startsWith("MemTotal:")) {
                    memTotal = parseMeminfoKbToBytes(line);
                } else if (line.startsWith("MemAvailable:")) {
                    memAvailable = parseMeminfoKbToBytes(line);
                } else if (line.startsWith("MemFree:")) {
                    memFree = Math.max(0L, parseMeminfoKbToBytes(line));
                } else if (line.startsWith("Buffers:")) {
                    buffers = Math.max(0L, parseMeminfoKbToBytes(line));
                } else if (line.startsWith("Cached:")) {
                    cached = Math.max(0L, parseMeminfoKbToBytes(line));
                }
            }
            if (memTotal <= 0L) {
                return null;
            }
            long available = memAvailable >= 0L ? memAvailable : (memFree + buffers + cached);
            return new long[]{memTotal, available};
        } catch (IOException e) {
            return null;
        }
    }

    private static long parseMeminfoKbToBytes(String line) {
        String[] parts = line.trim().split("\\s+");
        if (parts.length < 2) {
            return -1L;
        }
        long kb = parseNonNegativeLong(parts[1]);
        return kb >= 0L ? kb * 1024L : -1L;
    }

    private static long parseStatValue(Path statPath, String key) {
        if (statPath == null || !Files.isReadable(statPath)) {
            return -1L;
        }
        try {
            String prefix = key + " ";
            for (String line : Files.readAllLines(statPath, StandardCharsets.UTF_8)) {
                if (line.startsWith(prefix)) {
                    return parseNonNegativeLong(line.substring(prefix.length()).trim());
                }
            }
        } catch (IOException e) {
            return -1L;
        }
        return -1L;
    }

    private static String readTrimmed(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            return null;
        }
    }

    private static long parsePositiveLong(String raw) {
        long val = parseNonNegativeLong(raw);
        return val > 0L ? val : -1L;
    }

    private static long parseNonNegativeLong(String raw) {
        if (raw == null || raw.isEmpty()) {
            return -1L;
        }
        try {
            long val = Long.parseLong(raw);
            return val >= 0L ? val : -1L;
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private static SystemMemoryInfo buildMemoryInfo(long total, long used) {
        long safeTotal = Math.max(0L, total);
        long safeUsed = Math.min(safeTotal, Math.max(0L, used));
        long safeFree = Math.max(0L, safeTotal - safeUsed);
        double pct = safeTotal > 0L ? round1((safeUsed * 100.0) / safeTotal) : 0;
        return new SystemMemoryInfo(
                bytesToGb(safeTotal),
                bytesToGb(safeUsed),
                bytesToGb(safeFree),
                pct
        );
    }

    private JvmInfo collectJvm() {
        MemoryMXBean memBean = ManagementFactory.getMemoryMXBean();
        MemoryUsage heap = memBean.getHeapMemoryUsage();
        MemoryUsage nonHeap = memBean.getNonHeapMemoryUsage();

        long heapUsed = Math.max(0, heap.getUsed());
        long heapCommitted = Math.max(0, heap.getCommitted());
        long heapMax = heap.getMax() > 0 ? heap.getMax() : heapCommitted;
        double heapPct = heapMax > 0 ? round1((heapUsed * 100.0) / heapMax) : 0;

        RuntimeMXBean rt = ManagementFactory.getRuntimeMXBean();
        LocalDateTime startDt = LocalDateTime.ofInstant(Instant.ofEpochMilli(rt.getStartTime()), ZoneId.systemDefault());
        long uptimeMs = rt.getUptime();

        ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
        long gcCount = 0;
        long gcTime = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (gc.getCollectionCount() > 0) gcCount += gc.getCollectionCount();
            if (gc.getCollectionTime() > 0) gcTime += gc.getCollectionTime();
        }

        return new JvmInfo(
                bytesToMb(heapUsed),
                bytesToMb(heapCommitted),
                bytesToMb(heapMax),
                heapPct,
                bytesToMb(Math.max(0, nonHeap.getUsed())),
                bytesToMb(Math.max(0, nonHeap.getCommitted())),
                System.getProperty("java.version", ""),
                rt.getVmName(),
                System.getProperty("java.vendor", ""),
                startDt.format(DT_FMT),
                uptimeMs,
                formatDuration(uptimeMs),
                threadBean.getThreadCount(),
                threadBean.getDaemonThreadCount(),
                threadBean.getPeakThreadCount(),
                gcCount,
                gcTime
        );
    }

    private ServerInfo collectServer() {
        String hostName = "localhost";
        String hostIp = "127.0.0.1";
        try {
            InetAddress addr = InetAddress.getLocalHost();
            hostName = addr.getHostName();
            hostIp = addr.getHostAddress();
        } catch (Exception ignored) {
        }
        String[] profiles = environment.getActiveProfiles();
        String profileText = profiles.length == 0 ? "default" : String.join(", ", profiles);
        int onlineCount = 0;
        try {
            onlineCount = StpUtil.searchTokenValue("", 0, -1, false).size();
        } catch (Exception ignored) {
        }
        return new ServerInfo(
                hostName,
                hostIp,
                System.getProperty("os.name", ""),
                System.getProperty("os.version", ""),
                System.getProperty("os.arch", ""),
                System.getProperty("user.dir", ""),
                profileText,
                LocalDateTime.now().format(DT_FMT),
                onlineCount
        );
    }

    private PoolInfo collectPool() {
        try {
            HikariDataSource hikari = null;
            if (dataSource instanceof HikariDataSource h) {
                hikari = h;
            } else if (dataSource.isWrapperFor(HikariDataSource.class)) {
                hikari = dataSource.unwrap(HikariDataSource.class);
            }
            if (hikari != null) {
                HikariPoolMXBean mx = hikari.getHikariPoolMXBean();
                int active = mx != null ? mx.getActiveConnections() : 0;
                int idle = mx != null ? mx.getIdleConnections() : 0;
                int total = mx != null ? mx.getTotalConnections() : 0;
                int awaiting = mx != null ? mx.getThreadsAwaitingConnection() : 0;
                int maxPool = Math.max(1, hikari.getMaximumPoolSize());
                int minIdle = hikari.getMinimumIdle();
                double pct = round1((active * 100.0) / maxPool);
                return new PoolInfo(
                        hikari.getPoolName(),
                        active,
                        idle,
                        total,
                        awaiting,
                        maxPool,
                        minIdle,
                        pct
                );
            }
        } catch (Exception ignored) {
        }
        return new PoolInfo("默认连接池", 0, 0, 0, 0, 0, 0, 0);
    }

    private List<DiskInfo> collectDisks() {
        List<DiskInfo> list = new ArrayList<>();
        File[] roots = File.listRoots();
        if (roots == null) return list;
        for (File root : roots) {
            long total = root.getTotalSpace();
            if (total <= 0) continue;
            long free = Math.max(0, root.getUsableSpace());
            long used = Math.max(0, total - free);
            double pct = round1((used * 100.0) / total);
            list.add(new DiskInfo(
                    root.getPath(),
                    bytesToGb(total),
                    bytesToGb(used),
                    bytesToGb(free),
                    pct
            ));
        }
        return list;
    }

    private static double bytesToMb(long bytes) {
        return round1(bytes / (1024.0 * 1024.0));
    }

    private static double bytesToGb(long bytes) {
        return round2(bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private static double round1(double val) {
        return BigDecimal.valueOf(val).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private static double round2(double val) {
        return BigDecimal.valueOf(val).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static String formatDuration(long ms) {
        long sec = Math.max(0, ms / 1000);
        long days = sec / 86400;
        long hours = (sec % 86400) / 3600;
        long mins = (sec % 3600) / 60;
        long remSec = sec % 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) sb.append(days).append(" 天 ");
        if (hours > 0 || days > 0) sb.append(hours).append(" 小时 ");
        if (mins > 0 || hours > 0 || days > 0) sb.append(mins).append(" 分 ");
        sb.append(remSec).append(" 秒");
        return sb.toString();
    }
}
