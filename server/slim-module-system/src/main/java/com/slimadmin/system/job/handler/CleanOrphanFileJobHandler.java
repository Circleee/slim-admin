package com.slimadmin.system.job.handler;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.storage.FileStorageService;
import com.slimadmin.system.domain.SysFileEntity;
import com.slimadmin.system.job.SlimJobHandler;
import com.slimadmin.system.mapper.SysFileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 内置处理器：定期清理指定分类的过期临时文件
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CleanOrphanFileJobHandler implements SlimJobHandler {

    private final SysFileMapper fileMapper;
    private final FileStorageService storageService;
    private final ObjectMapper objectMapper;

    @Override
    public String code() {
        return "cleanOrphanFileJob";
    }

    @Override
    public String name() {
        return "清理过期临时文件";
    }

    @Override
    public String description() {
        return "按分类与保留天数自动清理过期临时附件并释放存储空间（参数 category 默认 temp，retainDays 默认 7 天）";
    }

    @Override
    public String defaultParam() {
        return "{\"category\": \"temp\", \"retainDays\": 7}";
    }

    @Override
    public String execute(String paramJson) throws Exception {
        String category = "temp";
        int retainDays = 7;
        if (paramJson != null && !paramJson.isBlank()) {
            JsonNode node = objectMapper.readTree(paramJson);
            if (node.has("category") && !node.get("category").asText("").isBlank()) {
                category = node.get("category").asText().trim();
            }
            if (node.has("retainDays")) {
                retainDays = Math.max(1, node.get("retainDays").asInt(7));
            }
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retainDays);
        List<SysFileEntity> expired = fileMapper.selectList(
                new LambdaQueryWrapper<SysFileEntity>()
                        .eq(SysFileEntity::getCategory, category)
                        .lt(SysFileEntity::getCreateTime, cutoff)
                        .last("LIMIT 500")
        );
        int removed = 0;
        int failed = 0;
        for (SysFileEntity item : expired) {
            try {
                // LocalFileStorageService.delete (deleteIfExists) 与 S3FileStorageService.delete (忽略 404)
                // 均已保证「文件不存在」时正常返回；抛出异常表示真实存储删除失败，必须保留库记录以便下次重试
                storageService.delete(item.getObjectKey());
            } catch (Exception ex) {
                failed += 1;
                log.warn("清理过期文件存储对象失败，保留数据库记录待重试：id={}, objectKey={}, reason={}",
                        item.getId(), item.getObjectKey(), ex.getMessage());
                continue;
            }
            fileMapper.deleteById(item.getId());
            removed += 1;
        }
        if (failed > 0) {
            return "分类「" + category + "」超过 " + retainDays + " 天的过期文件清理完成：成功 "
                    + removed + " 个，失败 " + failed + " 个（已保留记录待下次重试）";
        }
        return "已清理 " + removed + " 个分类「" + category + "」下超过 " + retainDays + " 天的过期文件";
    }
}
