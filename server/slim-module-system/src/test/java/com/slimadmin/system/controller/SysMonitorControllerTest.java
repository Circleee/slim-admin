package com.slimadmin.system.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SysMonitorControllerTest {

    @Test
    void shouldUseMemAvailableOnLinuxWhenCgroupHasNoLimit(@TempDir Path tempDir) throws Exception {
        Path meminfo = tempDir.resolve("meminfo");
        Files.writeString(meminfo, """
                MemTotal:        3912292 kB
                MemFree:          134428 kB
                MemAvailable:    1772300 kB
                Buffers:          736532 kB
                Cached:           992296 kB
                """, StandardCharsets.UTF_8);

        Path cgroupV2 = tempDir.resolve("cgroup-v2");
        Files.createDirectories(cgroupV2);
        Files.writeString(cgroupV2.resolve("memory.max"), "max\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV2.resolve("memory.current"), "619368448\n", StandardCharsets.UTF_8);

        SysMonitorController.SystemMemoryInfo info =
                SysMonitorController.readLinuxMemory(meminfo, cgroupV2, tempDir.resolve("cgroup-v1-missing"));

        assertNotNull(info);
        assertEquals(3.73, info.totalGb());
        assertEquals(2.04, info.usedGb());
        assertEquals(1.69, info.freeGb());
        assertEquals(54.7, info.usagePercent());
    }

    @Test
    void shouldUseCgroupV2WorkingSetWhenContainerLimitIsConfigured(@TempDir Path tempDir) throws Exception {
        Path meminfo = tempDir.resolve("meminfo");
        Files.writeString(meminfo, """
                MemTotal:        16777216 kB
                MemAvailable:     8388608 kB
                """, StandardCharsets.UTF_8);

        Path cgroupV2 = tempDir.resolve("cgroup-v2");
        Files.createDirectories(cgroupV2);
        long twoGb = 2L * 1024 * 1024 * 1024;
        long current = 600L * 1024 * 1024;
        long inactiveFile = 88L * 1024 * 1024;
        Files.writeString(cgroupV2.resolve("memory.max"), twoGb + "\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV2.resolve("memory.current"), current + "\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV2.resolve("memory.stat"),
                "anon 500000000\ninactive_file " + inactiveFile + "\n", StandardCharsets.UTF_8);

        SysMonitorController.SystemMemoryInfo info =
                SysMonitorController.readLinuxMemory(meminfo, cgroupV2, tempDir.resolve("cgroup-v1-missing"));

        assertNotNull(info);
        assertEquals(2.0, info.totalGb());
        assertEquals(0.5, info.usedGb());
        assertEquals(1.5, info.freeGb());
        assertEquals(25.0, info.usagePercent());
    }

    @Test
    void shouldUseCgroupV1WorkingSetWhenLimitIsBelowHostMemory(@TempDir Path tempDir) throws Exception {
        Path meminfo = tempDir.resolve("meminfo");
        Files.writeString(meminfo, """
                MemTotal:        8388608 kB
                MemAvailable:    4194304 kB
                """, StandardCharsets.UTF_8);

        Path cgroupV1 = tempDir.resolve("cgroup-v1");
        Files.createDirectories(cgroupV1);
        long oneGb = 1024L * 1024 * 1024;
        long usage = 512L * 1024 * 1024;
        long inactiveFile = 128L * 1024 * 1024;
        Files.writeString(cgroupV1.resolve("memory.limit_in_bytes"), oneGb + "\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV1.resolve("memory.usage_in_bytes"), usage + "\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV1.resolve("memory.stat"),
                "cache 200000000\ntotal_inactive_file " + inactiveFile + "\n", StandardCharsets.UTF_8);

        SysMonitorController.SystemMemoryInfo info =
                SysMonitorController.readLinuxMemory(meminfo, tempDir.resolve("cgroup-v2-missing"), cgroupV1);

        assertNotNull(info);
        assertEquals(1.0, info.totalGb());
        assertEquals(0.38, info.usedGb());
        assertEquals(0.63, info.freeGb());
        assertEquals(37.5, info.usagePercent());
    }

    @Test
    void shouldFallbackToProcMeminfoWhenCgroupV1HasUnlimitedValue(@TempDir Path tempDir) throws Exception {
        Path meminfo = tempDir.resolve("meminfo");
        Files.writeString(meminfo, """
                MemTotal:        4194304 kB
                MemAvailable:    3145728 kB
                """, StandardCharsets.UTF_8);

        Path cgroupV1 = tempDir.resolve("cgroup-v1");
        Files.createDirectories(cgroupV1);
        Files.writeString(cgroupV1.resolve("memory.limit_in_bytes"), "9223372036854771712\n", StandardCharsets.UTF_8);
        Files.writeString(cgroupV1.resolve("memory.usage_in_bytes"), "536870912\n", StandardCharsets.UTF_8);

        SysMonitorController.SystemMemoryInfo info =
                SysMonitorController.readLinuxMemory(meminfo, tempDir.resolve("cgroup-v2-missing"), cgroupV1);

        assertNotNull(info);
        assertEquals(4.0, info.totalGb());
        assertEquals(1.0, info.usedGb());
        assertEquals(3.0, info.freeGb());
        assertEquals(25.0, info.usagePercent());
    }

    @Test
    void shouldReturnNullWhenLinuxFilesDoNotExist(@TempDir Path tempDir) {
        SysMonitorController.SystemMemoryInfo info = SysMonitorController.readLinuxMemory(
                tempDir.resolve("no-meminfo"),
                tempDir.resolve("no-cgroup-v2"),
                tempDir.resolve("no-cgroup-v1"));
        assertNull(info);
    }
}
