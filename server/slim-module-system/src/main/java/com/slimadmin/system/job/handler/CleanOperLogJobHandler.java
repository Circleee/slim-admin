package com.slimadmin.system.job.handler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.system.domain.SysOperLogEntity;
import com.slimadmin.system.job.SlimJobHandler;
import com.slimadmin.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 内置处理器：定期清理过期操作日志
 */
@Component
@RequiredArgsConstructor
public class CleanOperLogJobHandler implements SlimJobHandler {

    private final SysOperLogMapper operLogMapper;
    private final ObjectMapper objectMapper;

    @Override
    public String code() {
        return "cleanOperLogJob";
    }

    @Override
    public String name() {
        return "清理过期操作日志";
    }

    @Override
    public String description() {
        return "按保留天数自动清理历史操作日志，避免日志记录持续膨胀（参数 retainDays，默认 90 天）";
    }

    @Override
    public String defaultParam() {
        return "{\"retainDays\": 90}";
    }

    @Override
    public String execute(String paramJson) throws Exception {
        int retainDays = 90;
        if (paramJson != null && !paramJson.isBlank()) {
            JsonNode node = objectMapper.readTree(paramJson);
            if (node.has("retainDays")) {
                retainDays = Math.max(1, node.get("retainDays").asInt(90));
            }
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retainDays);
        int deleted = operLogMapper.delete(
                new LambdaQueryWrapper<SysOperLogEntity>().lt(SysOperLogEntity::getOperTime, cutoff)
        );
        return "已清理 " + deleted + " 条过期操作日志（保留最近 " + retainDays + " 天）";
    }
}
