package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.SysMenuEntity;
import com.slimadmin.system.domain.SysMenuModuleEntity;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.domain.SysRoleMenuEntity;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysMenuMapper;
import com.slimadmin.system.mapper.SysMenuModuleMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysRoleMenuMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import com.slimadmin.system.security.StpInterfaceImpl;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 菜单模块与菜单/按钮权限核心业务服务
 */
@Service
@RequiredArgsConstructor
public class SysMenuService {

    public static final String DEFAULT_MODULE_CODE = "admin";
    private static final Pattern MODULE_CODE_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{2,64}$");
    private static final Pattern HTTP_URL_PATTERN = Pattern.compile("^https?://.*", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysMenuMapper menuMapper;
    private final SysMenuModuleMapper menuModuleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;

    public record MenuModuleRecord(
            String id,
            String moduleCode,
            String moduleName,
            int sortNo,
            boolean disabled,
            String remark,
            long menuCount,
            String createTime
    ) {}

    public record MenuModuleSaveRequest(
            String id,
            @NotBlank(message = "模块编码不能为空") String moduleCode,
            @NotBlank(message = "模块名称不能为空") String moduleName,
            Integer sortNo,
            Boolean disabled,
            String remark
    ) {}

    public record MenuNode(
            String id,
            String moduleCode,
            String parentId,
            String menuType,
            String menuName,
            String path,
            String component,
            String icon,
            String openMode,
            String frameSrc,
            boolean frameLoading,
            boolean keepAlive,
            boolean hiddenTag,
            boolean fixedTag,
            String activePath,
            boolean showParent,
            String extraIcon,
            String redirect,
            String enterTransition,
            String leaveTransition,
            String permCode,
            int sortNo,
            boolean visible,
            boolean disabled,
            List<MenuNode> children
    ) {}

    public record ModuleMenuGroup(
            String moduleCode,
            String moduleName,
            boolean disabled,
            List<MenuNode> menus
    ) {}

    public record ModuleUserAccess(
            String moduleCode,
            String moduleName,
            List<MenuNode> menus,
            List<String> permissions
    ) {}

    public record MenuSaveRequest(
            String id,
            String moduleCode,
            String parentId,
            @NotBlank(message = "菜单类型不能为空") String menuType,
            @NotBlank(message = "菜单名称不能为空") String menuName,
            String path,
            String component,
            String icon,
            String openMode,
            String frameSrc,
            Boolean frameLoading,
            Boolean keepAlive,
            Boolean hiddenTag,
            Boolean fixedTag,
            String activePath,
            Boolean showParent,
            String extraIcon,
            String redirect,
            String enterTransition,
            String leaveTransition,
            String permCode,
            Integer sortNo,
            Boolean visible,
            Boolean disabled
    ) {}

    private record UserRoleState(boolean isSuper, List<String> activeRoleIds) {}

    public List<MenuModuleRecord> listModules() {
        List<SysMenuModuleEntity> modules = menuModuleMapper.selectList(
                new LambdaQueryWrapper<SysMenuModuleEntity>()
                        .orderByAsc(SysMenuModuleEntity::getSortNo, SysMenuModuleEntity::getId)
        );
        List<SysMenuEntity> allMenus = menuMapper.selectList(null);
        Map<String, Long> countMap = allMenus.stream()
                .collect(Collectors.groupingBy(m -> normalizeModuleCode(m.getModuleCode()), Collectors.counting()));

        return modules.stream()
                .map(mod -> new MenuModuleRecord(
                        mod.getId(),
                        mod.getModuleCode(),
                        mod.getModuleName(),
                        mod.getSortNo() == null ? 0 : mod.getSortNo(),
                        Boolean.TRUE.equals(mod.getDisabled()),
                        mod.getRemark() == null ? "" : mod.getRemark(),
                        countMap.getOrDefault(mod.getModuleCode(), 0L),
                        mod.getCreateTime() == null ? "" : mod.getCreateTime().format(DT_FMT)
                ))
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public MenuModuleRecord saveModule(MenuModuleSaveRequest req) {
        String code = req.moduleCode().trim();
        if (!MODULE_CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException(400, "模块编码仅支持 2-64 位字母、数字、下划线或短横线");
        }
        Long dup = menuModuleMapper.selectCount(
                new LambdaQueryWrapper<SysMenuModuleEntity>().eq(SysMenuModuleEntity::getModuleCode, code)
        );
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "模块编码已存在：" + code);
        }
        SysMenuModuleEntity entity = new SysMenuModuleEntity();
        entity.setModuleCode(code);
        entity.setModuleName(req.moduleName().trim());
        entity.setSortNo(req.sortNo() == null ? 10 : req.sortNo());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());
        menuModuleMapper.insert(entity);

        SysMenuModuleEntity saved = menuModuleMapper.selectById(entity.getId());
        return new MenuModuleRecord(
                saved.getId(),
                saved.getModuleCode(),
                saved.getModuleName(),
                saved.getSortNo() == null ? 0 : saved.getSortNo(),
                Boolean.TRUE.equals(saved.getDisabled()),
                saved.getRemark() == null ? "" : saved.getRemark(),
                0L,
                saved.getCreateTime() == null ? "" : saved.getCreateTime().format(DT_FMT)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateModule(MenuModuleSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "模块 ID 不能为空");
        }
        SysMenuModuleEntity existing = menuModuleMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "菜单模块不存在");
        }
        if (DEFAULT_MODULE_CODE.equals(existing.getModuleCode())) {
            if (Boolean.TRUE.equals(req.disabled())) {
                throw new BusinessException(400, "内置管理后台模块不可停用");
            }
            if (!DEFAULT_MODULE_CODE.equals(req.moduleCode().trim())) {
                throw new BusinessException(400, "内置管理后台模块编码不可修改");
            }
        }
        existing.setModuleName(req.moduleName().trim());
        if (req.sortNo() != null) existing.setSortNo(req.sortNo());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark().trim());
        menuModuleMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteModule(String id) {
        SysMenuModuleEntity existing = menuModuleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "菜单模块不存在或已删除");
        }
        if (DEFAULT_MODULE_CODE.equals(existing.getModuleCode())) {
            throw new BusinessException(400, "内置管理后台模块不可删除");
        }
        Long menuCount = menuMapper.selectCount(
                new LambdaQueryWrapper<SysMenuEntity>().eq(SysMenuEntity::getModuleCode, existing.getModuleCode())
        );
        if (menuCount != null && menuCount > 0) {
            throw new BusinessException(400, "该模块下仍有 " + menuCount + " 项菜单配置，请先清空后再删除");
        }
        menuModuleMapper.deleteById(id);
    }

    public List<MenuNode> fullTree(String moduleCode) {
        LambdaQueryWrapper<SysMenuEntity> qw = new LambdaQueryWrapper<SysMenuEntity>()
                .orderByAsc(SysMenuEntity::getSortNo, SysMenuEntity::getId);
        if (moduleCode != null && !moduleCode.isBlank()) {
            qw.eq(SysMenuEntity::getModuleCode, moduleCode.trim());
        }
        List<SysMenuEntity> all = menuMapper.selectList(qw);
        return buildTree(all);
    }

    public List<ModuleMenuGroup> treeByModules() {
        List<SysMenuModuleEntity> modules = menuModuleMapper.selectList(
                new LambdaQueryWrapper<SysMenuModuleEntity>()
                        .orderByAsc(SysMenuModuleEntity::getSortNo, SysMenuModuleEntity::getId)
        );
        List<SysMenuEntity> allMenus = menuMapper.selectList(
                new LambdaQueryWrapper<SysMenuEntity>()
                        .orderByAsc(SysMenuEntity::getSortNo, SysMenuEntity::getId)
        );
        Map<String, List<SysMenuEntity>> menusByModule = new LinkedHashMap<>();
        for (SysMenuEntity m : allMenus) {
            menusByModule.computeIfAbsent(normalizeModuleCode(m.getModuleCode()), k -> new ArrayList<>()).add(m);
        }

        List<ModuleMenuGroup> groups = new ArrayList<>();
        Set<String> seenCodes = new HashSet<>();
        for (SysMenuModuleEntity mod : modules) {
            seenCodes.add(mod.getModuleCode());
            List<SysMenuEntity> modMenus = menusByModule.getOrDefault(mod.getModuleCode(), List.of());
            groups.add(new ModuleMenuGroup(
                    mod.getModuleCode(),
                    mod.getModuleName(),
                    Boolean.TRUE.equals(mod.getDisabled()),
                    buildTree(modMenus)
            ));
        }
        for (Map.Entry<String, List<SysMenuEntity>> entry : menusByModule.entrySet()) {
            if (seenCodes.add(entry.getKey())) {
                groups.add(new ModuleMenuGroup(
                        entry.getKey(),
                        entry.getKey(),
                        false,
                        buildTree(entry.getValue())
                ));
            }
        }
        return groups;
    }

    /**
     * 返回当前登录用户在指定模块下已授权的全部导航菜单（含 visible=false 隐藏页，前端负责侧栏显隐过滤，
     * 从而保留隐藏页的路由授权、activePath 高亮、keepAlive/hiddenTag/动效等元数据）
     */
    public List<MenuNode> userMenuTree(String moduleCode) {
        String code = normalizeModuleCode(moduleCode);
        SysMenuModuleEntity module = findModuleByCode(code);
        if (module != null && Boolean.TRUE.equals(module.getDisabled())) {
            return List.of();
        }
        List<SysMenuEntity> authorized = loadAuthorizedMenusByState(code, loadCurrentUserRoleState());
        List<SysMenuEntity> navMenus = authorized.stream()
                .filter(m -> !"F".equalsIgnoreCase(m.getMenuType()))
                .toList();
        return buildTree(navMenus);
    }

    public ModuleUserAccess userModuleAccess(String moduleCode) {
        String code = normalizeModuleCode(moduleCode);
        SysMenuModuleEntity module = findModuleByCode(code);
        if (module == null) {
            throw new BusinessException(404, "菜单模块不存在：" + code);
        }
        if (Boolean.TRUE.equals(module.getDisabled())) {
            throw new BusinessException(403, "菜单模块已停用，暂不可访问");
        }
        UserRoleState roleState = loadCurrentUserRoleState();
        List<SysMenuEntity> authorized = loadAuthorizedMenusByState(code, roleState);
        List<SysMenuEntity> navMenus = authorized.stream()
                .filter(m -> !"F".equalsIgnoreCase(m.getMenuType()))
                .toList();
        List<String> permissions = roleState.isSuper()
                ? List.of("*")
                : authorized.stream()
                        .map(SysMenuEntity::getPermCode)
                        .filter(p -> p != null && !p.isBlank())
                        .map(String::trim)
                        .distinct()
                        .toList();
        return new ModuleUserAccess(
                module.getModuleCode(),
                module.getModuleName(),
                buildTree(navMenus),
                permissions
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public String saveMenu(MenuSaveRequest req) {
        String parentId = (req.parentId() == null || req.parentId().isBlank()) ? "0" : req.parentId().trim();
        String targetModuleCode = normalizeModuleCode(req.moduleCode());

        if (!"0".equals(parentId)) {
            SysMenuEntity parent = menuMapper.selectById(parentId);
            if (parent == null) {
                throw new BusinessException(400, "上级菜单不存在");
            }
            targetModuleCode = normalizeModuleCode(parent.getModuleCode());
        } else {
            ensureModuleExists(targetModuleCode);
        }

        String menuType = normalizeMenuType(req.menuType());
        String openMode = "C".equals(menuType) ? normalizeOpenMode(req.openMode()) : "INTERNAL";
        String path = trimOrEmpty(req.path());
        String frameSrc = trimOrEmpty(req.frameSrc());
        validateMenuLinks(menuType, openMode, path, frameSrc);

        SysMenuEntity entity = new SysMenuEntity();
        entity.setModuleCode(targetModuleCode);
        entity.setParentId(parentId);
        entity.setMenuType(menuType);
        entity.setMenuName(req.menuName().trim());
        entity.setPath(normalizeIframePath(openMode, path, null));
        entity.setComponent(trimOrEmpty(req.component()));
        entity.setIcon(trimOrEmpty(req.icon()));
        entity.setOpenMode(openMode);
        entity.setFrameSrc("IFRAME".equals(openMode) ? frameSrc : "");
        entity.setFrameLoading(req.frameLoading() == null || req.frameLoading());
        entity.setKeepAlive(req.keepAlive() == null || req.keepAlive());
        entity.setHiddenTag(Boolean.TRUE.equals(req.hiddenTag()));
        entity.setFixedTag(Boolean.TRUE.equals(req.fixedTag()));
        entity.setActivePath(trimOrEmpty(req.activePath()));
        entity.setShowParent(req.showParent() == null || req.showParent());
        entity.setExtraIcon(trimOrEmpty(req.extraIcon()));
        entity.setRedirect(trimOrEmpty(req.redirect()));
        entity.setEnterTransition(trimOrEmpty(req.enterTransition()));
        entity.setLeaveTransition(trimOrEmpty(req.leaveTransition()));
        entity.setPermCode(trimOrEmpty(req.permCode()));
        entity.setSortNo(req.sortNo() == null ? 10 : req.sortNo());
        entity.setVisible(req.visible() == null || req.visible());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        menuMapper.insert(entity);

        if ("C".equals(menuType) && "IFRAME".equals(openMode) && entity.getPath().isBlank()) {
            entity.setPath("/iframe/" + entity.getId());
            menuMapper.updateById(entity);
        }
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateMenu(MenuSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "菜单 ID 不能为空");
        }
        SysMenuEntity existing = menuMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "菜单不存在");
        }
        String currentModule = normalizeModuleCode(existing.getModuleCode());
        if (req.parentId() != null) {
            String targetPid = req.parentId().isBlank() ? "0" : req.parentId().trim();
            if (req.id().equals(targetPid)) {
                throw new BusinessException(400, "上级菜单不能选择自身");
            }
            if (!"0".equals(targetPid)) {
                SysMenuEntity parent = menuMapper.selectById(targetPid);
                if (parent == null) {
                    throw new BusinessException(400, "上级菜单不存在");
                }
                if (!currentModule.equals(normalizeModuleCode(parent.getModuleCode()))) {
                    throw new BusinessException(400, "上级菜单必须与当前节点属于同一菜单模块");
                }
                if (isDescendantMenu(req.id(), targetPid)) {
                    throw new BusinessException(400, "上级菜单不能选择当前节点的下级菜单");
                }
            }
            existing.setParentId(targetPid);
        }

        String menuType = normalizeMenuType(req.menuType());
        String openMode = "C".equals(menuType)
                ? normalizeOpenMode(req.openMode() != null ? req.openMode() : existing.getOpenMode())
                : "INTERNAL";
        String nextPath = req.path() != null ? req.path().trim() : trimOrEmpty(existing.getPath());
        String nextFrameSrc = req.frameSrc() != null ? req.frameSrc().trim() : trimOrEmpty(existing.getFrameSrc());
        validateMenuLinks(menuType, openMode, nextPath, nextFrameSrc);

        existing.setModuleCode(currentModule);
        existing.setMenuType(menuType);
        existing.setMenuName(req.menuName().trim());
        existing.setOpenMode(openMode);
        existing.setPath(normalizeIframePath(openMode, nextPath, existing.getId()));
        existing.setFrameSrc("IFRAME".equals(openMode) ? nextFrameSrc : "");
        if (req.component() != null) existing.setComponent(req.component().trim());
        if (req.icon() != null) existing.setIcon(req.icon().trim());
        if (req.frameLoading() != null) existing.setFrameLoading(req.frameLoading());
        if (req.keepAlive() != null) existing.setKeepAlive(req.keepAlive());
        if (req.hiddenTag() != null) existing.setHiddenTag(req.hiddenTag());
        if (req.fixedTag() != null) existing.setFixedTag(req.fixedTag());
        if (req.activePath() != null) existing.setActivePath(req.activePath().trim());
        if (req.showParent() != null) existing.setShowParent(req.showParent());
        if (req.extraIcon() != null) existing.setExtraIcon(req.extraIcon().trim());
        if (req.redirect() != null) existing.setRedirect(req.redirect().trim());
        if (req.enterTransition() != null) existing.setEnterTransition(req.enterTransition().trim());
        if (req.leaveTransition() != null) existing.setLeaveTransition(req.leaveTransition().trim());
        if (req.permCode() != null) existing.setPermCode(req.permCode().trim());
        if (req.sortNo() != null) existing.setSortNo(req.sortNo());
        if (req.visible() != null) existing.setVisible(req.visible());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        menuMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMenu(String id) {
        Long childCount = menuMapper.selectCount(
                new LambdaQueryWrapper<SysMenuEntity>().eq(SysMenuEntity::getParentId, id)
        );
        if (childCount != null && childCount > 0) {
            throw new BusinessException(400, "请先删除下级子菜单或按钮权限");
        }
        int rows = menuMapper.deleteById(id);
        if (rows == 0) {
            throw new BusinessException(404, "菜单不存在或已删除");
        }
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenuEntity>().eq(SysRoleMenuEntity::getMenuId, id));
    }

    private void validateMenuLinks(String menuType, String openMode, String path, String frameSrc) {
        if (!"C".equals(menuType)) return;
        if ("IFRAME".equals(openMode)) {
            if (frameSrc.isBlank()) {
                throw new BusinessException(400, "内嵌页面必须填写外站地址（frameSrc）");
            }
            if (!HTTP_URL_PATTERN.matcher(frameSrc).matches() && !frameSrc.startsWith("/")) {
                throw new BusinessException(400, "内嵌地址仅支持 http://、https:// 或站内 / 开头路径");
            }
        } else if ("BLANK".equals(openMode)) {
            if (path.isBlank() || !HTTP_URL_PATTERN.matcher(path).matches()) {
                throw new BusinessException(400, "外链菜单路由地址必须以 http:// 或 https:// 开头");
            }
        }
    }

    private String normalizeIframePath(String openMode, String rawPath, String existingId) {
        if (!"IFRAME".equals(openMode)) return rawPath;
        if (rawPath.isBlank()) {
            return existingId != null && !existingId.isBlank() ? "/iframe/" + existingId : "";
        }
        if (rawPath.startsWith("/iframe/")) {
            return rawPath;
        }
        String clean = rawPath.replaceFirst("^/+", "");
        return "/iframe/" + clean;
    }

    private String trimOrEmpty(String raw) {
        return raw == null ? "" : raw.trim();
    }

    private UserRoleState loadCurrentUserRoleState() {
        String userId = StpUtil.getLoginIdAsString();
        List<SysUserRoleEntity> links = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId)
        );
        if (links.isEmpty()) {
            return new UserRoleState(false, List.of());
        }
        List<String> roleIds = links.stream().map(SysUserRoleEntity::getRoleId).toList();
        List<SysRoleEntity> roles = roleMapper.selectList(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .in(SysRoleEntity::getId, roleIds)
                        .eq(SysRoleEntity::getDisabled, false)
        );
        boolean isSuper = roles.stream().anyMatch(r -> StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(r.getRoleCode()));
        List<String> activeRoleIds = roles.stream().map(SysRoleEntity::getId).distinct().toList();
        return new UserRoleState(isSuper, activeRoleIds);
    }

    private List<SysMenuEntity> loadAuthorizedMenusByState(String moduleCode, UserRoleState roleState) {
        if (roleState.isSuper()) {
            return menuMapper.selectList(
                    new LambdaQueryWrapper<SysMenuEntity>()
                            .eq(SysMenuEntity::getModuleCode, moduleCode)
                            .eq(SysMenuEntity::getDisabled, false)
                            .orderByAsc(SysMenuEntity::getSortNo, SysMenuEntity::getId)
            );
        }
        if (roleState.activeRoleIds().isEmpty()) {
            return List.of();
        }
        List<SysRoleMenuEntity> rms = roleMenuMapper.selectList(
                new LambdaQueryWrapper<SysRoleMenuEntity>().in(SysRoleMenuEntity::getRoleId, roleState.activeRoleIds())
        );
        if (rms.isEmpty()) {
            return List.of();
        }
        Set<String> allowedIds = rms.stream().map(SysRoleMenuEntity::getMenuId).collect(Collectors.toSet());
        return menuMapper.selectList(
                new LambdaQueryWrapper<SysMenuEntity>()
                        .in(SysMenuEntity::getId, allowedIds)
                        .eq(SysMenuEntity::getModuleCode, moduleCode)
                        .eq(SysMenuEntity::getDisabled, false)
                        .orderByAsc(SysMenuEntity::getSortNo, SysMenuEntity::getId)
        );
    }

    private SysMenuModuleEntity findModuleByCode(String moduleCode) {
        return menuModuleMapper.selectOne(
                new LambdaQueryWrapper<SysMenuModuleEntity>()
                        .eq(SysMenuModuleEntity::getModuleCode, moduleCode)
                        .last("LIMIT 1")
        );
    }

    private void ensureModuleExists(String moduleCode) {
        if (findModuleByCode(moduleCode) == null) {
            throw new BusinessException(400, "所属菜单模块不存在：" + moduleCode);
        }
    }

    private String normalizeModuleCode(String raw) {
        return (raw == null || raw.isBlank()) ? DEFAULT_MODULE_CODE : raw.trim();
    }

    private String normalizeMenuType(String raw) {
        if ("M".equalsIgnoreCase(raw)) return "M";
        if ("F".equalsIgnoreCase(raw)) return "F";
        return "C";
    }

    private String normalizeOpenMode(String raw) {
        if ("IFRAME".equalsIgnoreCase(raw)) return "IFRAME";
        if ("BLANK".equalsIgnoreCase(raw)) return "BLANK";
        return "INTERNAL";
    }

    private boolean isDescendantMenu(String menuId, String candidateParentId) {
        List<SysMenuEntity> all = menuMapper.selectList(null);
        Map<String, String> parentMap = new HashMap<>();
        for (SysMenuEntity m : all) {
            parentMap.put(m.getId(), m.getParentId());
        }
        Set<String> seen = new HashSet<>();
        String cur = candidateParentId;
        while (cur != null && !cur.isBlank() && !"0".equals(cur) && seen.add(cur)) {
            if (menuId.equals(cur)) {
                return true;
            }
            cur = parentMap.get(cur);
        }
        return false;
    }

    private List<MenuNode> buildTree(List<SysMenuEntity> list) {
        Map<String, List<SysMenuEntity>> byParent = new LinkedHashMap<>();
        Set<String> allIds = new HashSet<>();
        for (SysMenuEntity m : list) {
            allIds.add(m.getId());
            String pid = (m.getParentId() == null || m.getParentId().isBlank()) ? "0" : m.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(m);
        }
        List<MenuNode> roots = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        for (SysMenuEntity m : list) {
            String pid = (m.getParentId() == null || m.getParentId().isBlank()) ? "0" : m.getParentId();
            if ("0".equals(pid) || !allIds.contains(pid)) {
                if (visited.add(m.getId())) {
                    roots.add(toNode(m, byParent, visited));
                }
            }
        }
        return roots;
    }

    private MenuNode toNode(SysMenuEntity m, Map<String, List<SysMenuEntity>> byParent, Set<String> visited) {
        List<MenuNode> children = new ArrayList<>();
        for (SysMenuEntity c : byParent.getOrDefault(m.getId(), List.of())) {
            if (visited.add(c.getId())) {
                children.add(toNode(c, byParent, visited));
            }
        }
        return new MenuNode(
                m.getId(),
                normalizeModuleCode(m.getModuleCode()),
                m.getParentId(),
                m.getMenuType(),
                m.getMenuName(),
                trimOrEmpty(m.getPath()),
                trimOrEmpty(m.getComponent()),
                trimOrEmpty(m.getIcon()),
                normalizeOpenMode(m.getOpenMode()),
                trimOrEmpty(m.getFrameSrc()),
                !Boolean.FALSE.equals(m.getFrameLoading()),
                !Boolean.FALSE.equals(m.getKeepAlive()),
                Boolean.TRUE.equals(m.getHiddenTag()),
                Boolean.TRUE.equals(m.getFixedTag()),
                trimOrEmpty(m.getActivePath()),
                !Boolean.FALSE.equals(m.getShowParent()),
                trimOrEmpty(m.getExtraIcon()),
                trimOrEmpty(m.getRedirect()),
                trimOrEmpty(m.getEnterTransition()),
                trimOrEmpty(m.getLeaveTransition()),
                trimOrEmpty(m.getPermCode()),
                m.getSortNo() == null ? 0 : m.getSortNo(),
                Boolean.TRUE.equals(m.getVisible()),
                Boolean.TRUE.equals(m.getDisabled()),
                children
        );
    }
}
