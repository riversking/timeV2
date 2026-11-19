-- 动态审核中心菜单初始化（timer_admin）
-- 执行一次即可；依赖已存在的审批中心父菜单 APPROVAL_SYSTEM
-- 菜单采用 timer_menu + timer_role_menu 双写：只插菜单不授权不会显示

INSERT INTO timer_menu
  (parent_id, menu_name, menu_code, menu_type, menu_scope, route_path, icon,
   permission_code, sort_order, status, component, create_user, create_time,
   update_user, update_time, is_deleted)
SELECT p.id, '动态审核', 'MOMENT_REVIEW_CENTER', 0, 1, '/approval/review', '',
       'approval:review', 3, 1, '/approval/ReviewCenter', 'system', NOW(),
       'system', NOW(), 0
FROM timer_menu p
WHERE p.menu_code = 'APPROVAL_SYSTEM'
  AND p.is_deleted = 0
  AND NOT EXISTS (
    SELECT 1 FROM timer_menu m
    WHERE m.menu_code = 'MOMENT_REVIEW_CENTER' AND m.is_deleted = 0
  );

INSERT INTO timer_role_menu
  (role_code, menu_code, create_user, create_time, update_user, update_time, is_deleted)
SELECT 'SYSTEM_ADMIN', 'MOMENT_REVIEW_CENTER', 'system', NOW(), 'system', NOW(), 0
FROM DUAL
WHERE NOT EXISTS (
  SELECT 1 FROM timer_role_menu rm
  WHERE rm.role_code = 'SYSTEM_ADMIN'
    AND rm.menu_code = 'MOMENT_REVIEW_CENTER'
    AND rm.is_deleted = 0
);

-- 如需给其他角色授权，追加对应 role_code 的 timer_role_menu 记录：
-- INSERT INTO timer_role_menu (role_code, menu_code, create_user, create_time, update_user, update_time, is_deleted)
-- SELECT 'USER_ADMIN', 'MOMENT_REVIEW_CENTER', 'system', NOW(), 'system', NOW(), 0;

-- 回滚：
-- UPDATE timer_role_menu SET is_deleted = 1, update_time = NOW()
--  WHERE menu_code = 'MOMENT_REVIEW_CENTER' AND is_deleted = 0;
-- UPDATE timer_menu SET is_deleted = 1, update_time = NOW()
--  WHERE menu_code = 'MOMENT_REVIEW_CENTER' AND is_deleted = 0;