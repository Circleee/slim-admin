package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.crypto.SecretCryptoUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysNotifyChannelEntity;
import com.slimadmin.system.mapper.SysNotifyChannelMapper;
import com.slimadmin.system.service.notify.NotifyChannelSender;
import com.slimadmin.system.service.notify.NotifyChannelSender.SendOutcome;
import com.slimadmin.system.service.notify.UnifiedMessageDispatcher;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 通知通道配置服务（内置站内信通道，支持通用回调扩展）
 */
@Service
@RequiredArgsConstructor
public class SysNotifyChannelService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> SUPPORTED_TYPES = Set.of(
            NotifyChannelSender.TYPE_IN_APP,
            NotifyChannelSender.TYPE_WEBHOOK
    );

    private final SysNotifyChannelMapper channelMapper;
    private final UnifiedMessageDispatcher dispatcher;
    private final ObjectMapper objectMapper;

    public record ChannelRecord(
            String id,
            String channelCode,
            String channelName,
            String channelType,
            String webhookUrl,
            boolean hasSecret,
            boolean enabled,
            boolean isDefault,
            boolean builtin,
            String remark,
            String updateTime
    ) {}

    public record ChannelSaveRequest(
            String id,
            @NotBlank(message = "通道编码不能为空") String channelCode,
            @NotBlank(message = "通道名称不能为空") String channelName,
            @NotBlank(message = "通道类型不能为空") String channelType,
            String webhookUrl,
            String webhookSecret,
            Boolean clearSecret,
            Boolean enabled,
            Boolean isDefault,
            String remark
    ) {}

    public record ChannelTestRequest(
            String title,
            String content
    ) {}

    public record ChannelTestResult(
            boolean success,
            int deliveredCount,
            String message
    ) {}

    public PageResult<ChannelRecord> pageChannels(String keyword, String channelType, Boolean enabled, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysNotifyChannelEntity> qw = new LambdaQueryWrapper<SysNotifyChannelEntity>()
                .eq(channelType != null && !channelType.isBlank(), SysNotifyChannelEntity::getChannelType,
                        channelType == null ? null : channelType.trim().toUpperCase(Locale.ROOT))
                .eq(enabled != null, SysNotifyChannelEntity::getEnabled, enabled);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(SysNotifyChannelEntity::getChannelName, kw)
                    .or()
                    .like(SysNotifyChannelEntity::getChannelCode, kw));
        }
        qw.orderByDesc(SysNotifyChannelEntity::getBuiltin)
                .orderByDesc(SysNotifyChannelEntity::getIsDefault)
                .orderByDesc(SysNotifyChannelEntity::getCreateTime);
        Page<SysNotifyChannelEntity> page = channelMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getRecords().stream().map(this::toRecord).toList()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public ChannelRecord saveChannel(ChannelSaveRequest req) {
        String code = req.channelCode().trim();
        String type = normalizeType(req.channelType());
        checkCodeUnique(code, null);

        SysNotifyChannelEntity entity = new SysNotifyChannelEntity();
        entity.setChannelCode(code);
        entity.setChannelName(req.channelName().trim());
        entity.setChannelType(type);
        entity.setConfigJson(buildConfigJson(type, req.webhookUrl(), req.webhookSecret(), false, null));
        entity.setEnabled(req.enabled() == null || req.enabled());
        entity.setIsDefault(Boolean.TRUE.equals(req.isDefault()));
        entity.setBuiltin(false);
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());
        channelMapper.insert(entity);
        return toRecord(channelMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public ChannelRecord updateChannel(ChannelSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "通道编号不能为空");
        }
        SysNotifyChannelEntity existing = channelMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "通知通道不存在");
        }
        String code = req.channelCode().trim();
        if (Boolean.TRUE.equals(existing.getBuiltin()) && !code.equals(existing.getChannelCode())) {
            throw new BusinessException(400, "内置通道不允许修改编码");
        }
        checkCodeUnique(code, existing.getId());

        String type = Boolean.TRUE.equals(existing.getBuiltin())
                ? existing.getChannelType()
                : normalizeType(req.channelType());

        existing.setChannelCode(code);
        existing.setChannelName(req.channelName().trim());
        existing.setChannelType(type);
        existing.setConfigJson(buildConfigJson(
                type,
                req.webhookUrl(),
                req.webhookSecret(),
                Boolean.TRUE.equals(req.clearSecret()),
                existing.getConfigJson()
        ));
        if (req.enabled() != null) {
            existing.setEnabled(req.enabled());
        }
        if (req.isDefault() != null) {
            existing.setIsDefault(req.isDefault());
        }
        existing.setRemark(req.remark() == null ? "" : req.remark().trim());
        channelMapper.updateById(existing);
        return toRecord(channelMapper.selectById(existing.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public ChannelRecord toggleStatus(String id, boolean enabled) {
        SysNotifyChannelEntity existing = channelMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "通知通道不存在");
        }
        existing.setEnabled(enabled);
        channelMapper.updateById(existing);
        return toRecord(channelMapper.selectById(id));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteChannel(String id) {
        SysNotifyChannelEntity existing = channelMapper.selectById(id);
        if (existing == null) {
            return;
        }
        if (Boolean.TRUE.equals(existing.getBuiltin())) {
            throw new BusinessException(400, "内置站内信通道不允许删除");
        }
        channelMapper.deleteById(id);
    }

    public ChannelTestResult sendTest(String id, ChannelTestRequest req) {
        SysNotifyChannelEntity existing = channelMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "通知通道不存在");
        }
        String userId = StpUtil.getLoginIdAsString();
        String title = (req == null || req.title() == null || req.title().isBlank())
                ? "通知通道连通性测试"
                : req.title().trim();
        String content = (req == null || req.content() == null || req.content().isBlank())
                ? "这是一条来自「" + existing.getChannelName() + "」的测试消息，用于验证通知投递链路正常。"
                : req.content().trim();

        MessageSendRequest msgReq = MessageSendRequest.builder()
                .category(MessageSendRequest.CATEGORY_SYSTEM)
                .level(MessageSendRequest.LEVEL_INFO)
                .title(title)
                .content(content)
                .targetRoute("/sys/message")
                .bizType("CHANNEL_TEST")
                .bizId(existing.getChannelCode())
                .senderName("通道测试")
                .recipientUserIds(List.of(userId))
                .build();

        SendOutcome outcome = dispatcher.dispatchSingleChannel(existing, msgReq);
        return new ChannelTestResult(
                outcome.success(),
                outcome.deliveredCount(),
                outcome.success() ? "测试消息已发送" : outcome.errorMessage()
        );
    }

    private String normalizeType(String raw) {
        String type = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!SUPPORTED_TYPES.contains(type)) {
            throw new BusinessException(400, "当前仅支持站内信（IN_APP）与通用回调（WEBHOOK）通道");
        }
        return type;
    }

    private void checkCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<SysNotifyChannelEntity> qw = new LambdaQueryWrapper<SysNotifyChannelEntity>()
                .eq(SysNotifyChannelEntity::getChannelCode, code);
        if (excludeId != null && !excludeId.isBlank()) {
            qw.ne(SysNotifyChannelEntity::getId, excludeId);
        }
        Long count = channelMapper.selectCount(qw);
        if (count != null && count > 0) {
            throw new BusinessException(400, "通道编码已存在：" + code);
        }
    }

    private String buildConfigJson(
            String type,
            String webhookUrl,
            String webhookSecret,
            boolean clearSecret,
            String existingConfigJson
    ) {
        if (!NotifyChannelSender.TYPE_WEBHOOK.equals(type)) {
            return "{}";
        }
        String url = webhookUrl == null ? "" : webhookUrl.trim();
        if (!(url.startsWith("http://") || url.startsWith("https://"))) {
            throw new BusinessException(400, "通用回调通道必须填写有效的 http:// 或 https:// 地址");
        }
        Map<String, Object> oldCfg = parseConfig(existingConfigJson);
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("url", url);
        if (clearSecret) {
            cfg.put("secret", "");
        } else if (webhookSecret != null && !webhookSecret.isBlank()) {
            cfg.put("secret", SecretCryptoUtil.encrypt(webhookSecret.trim()));
        } else if (oldCfg.get("secret") != null) {
            cfg.put("secret", oldCfg.get("secret"));
        }
        try {
            return objectMapper.writeValueAsString(cfg);
        } catch (Exception e) {
            throw new BusinessException(500, "序列化通道配置失败");
        }
    }

    private Map<String, Object> parseConfig(String raw) {
        if (raw == null || raw.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(raw, new TypeReference<>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }

    private ChannelRecord toRecord(SysNotifyChannelEntity e) {
        Map<String, Object> cfg = parseConfig(e.getConfigJson());
        String url = cfg.get("url") == null ? "" : String.valueOf(cfg.get("url"));
        String secret = cfg.get("secret") == null ? "" : String.valueOf(cfg.get("secret"));
        return new ChannelRecord(
                e.getId(),
                e.getChannelCode(),
                e.getChannelName(),
                e.getChannelType(),
                url,
                !secret.isBlank(),
                Boolean.TRUE.equals(e.getEnabled()),
                Boolean.TRUE.equals(e.getIsDefault()),
                Boolean.TRUE.equals(e.getBuiltin()),
                e.getRemark() == null ? "" : e.getRemark(),
                e.getUpdateTime() == null ? "" : e.getUpdateTime().format(DT_FMT)
        );
    }
}
