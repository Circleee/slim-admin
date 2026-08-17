package com.slimadmin.system.job.handler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.system.domain.SysLoginLogEntity;
import com.slimadmin.system.job.SlimJobHandler;
import com.slimadmin.system.mapper.SysLoginLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 内置处理器：定期清理过期登录日志
 */
@Component
@RequiredArgsConstructor
public class CleanLoginLogJobHandler implements SlimJobHandler {

    private final SysLoginLogMapper loginLogMapper;
    private final ObjectMapper objectMapper;

    @Override
    public String code() {
        return "cleanLoginLogJob";
    }

    @Override
    public String name() {
        return "清理过期登录日志";
    }

    @Override
    public String description() {
        return "按保留天数自动清理历史登录审计记录（参数 retainDays，默认 90 天）";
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
        int deleted = loginLogMapper.delete(
                new LambdaQueryWrapper<SysLoginLogEntity>().lt(SysLoginLogEntity::getLoginTime, cutoff)
        );
        return "已清理 " + deleted + " 条过期登录日志（保留最近 " + retainDays + " 天）";
    }
}
