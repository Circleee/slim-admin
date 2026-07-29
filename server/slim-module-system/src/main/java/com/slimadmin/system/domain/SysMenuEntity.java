package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu")
public class SysMenuEntity extends BaseEntity {

    /** 所属菜单模块编码（默认 admin 代表管理后台，其他编码对应独立前台应用） */
    private String moduleCode;
    private String parentId;
    /** M=目录, C=菜单, F=按钮权限 */
    private String menuType;
    private String menuName;
    private String path;
    /** 前端页面组件路径或视图标识（选填，供独立前台动态路由映射） */
    private String component;
    private String icon;
    /** INTERNAL=站内打开, IFRAME=当前页内嵌, BLANK=新窗口外链 */
    private String openMode;
    /** IFRAME 模式内嵌外站地址 */
    private String frameSrc;
    /** IFRAME 首次加载是否开启加载动画 */
    private Boolean frameLoading;
    /** 页面级 keep-alive 缓存开关（默认 true） */
    private Boolean keepAlive;
    /** 打开该页面时是否不在多标签栏展示 */
    private Boolean hiddenTag;
    /** 是否固定在多标签栏不可关闭 */
    private Boolean fixedTag;
    /** 隐藏页打开时高亮指定的归属菜单路径 */
    private String activePath;
    /** 目录下仅 1 个可见子菜单时是否保留父级折叠（false 则直接提升展示） */
    private Boolean showParent;
    /** 菜单右侧附加图标名或文字徽标（如 NEW / HOT / Star） */
    private String extraIcon;
    /** 目录或菜单默认重定向路径 */
    private String redirect;
    /** 单页入场过渡动画名 */
    private String enterTransition;
    /** 单页离场过渡动画名 */
    private String leaveTransition;
    private String permCode;
    private Integer sortNo;
    private Boolean visible;
    private Boolean disabled;
}
