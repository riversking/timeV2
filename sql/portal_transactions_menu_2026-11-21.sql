-- 门户「交易动态」菜单初始化（timer_admin）
-- 门户菜单由 getPortalMenuTree 按 menu_scope=2 + status=1 返回，不依赖角色授权。
-- 执行一次即可（幂等）。

INSERT INTO timer_menu
  (parent_id, menu_name, menu_code, menu_type, menu_scope, route_path, icon,
   permission_code, sort_order, status, component, create_user, create_time,
   update_user, update_time, is_deleted)
SELECT 0, '交易', 'PORTAL_TRANSACTIONS', 0, 2, '/portal/transactions', 'Swap',
       '', 45, 1, '/portal/PortalTransactions', 'system', NOW(),
       'system', NOW(), 0
FROM DUAL
WHERE NOT EXISTS (
    SELECT 1 FROM timer_menu m
    WHERE m.menu_code = 'PORTAL_TRANSACTIONS' AND m.is_deleted = 0
  );

-- 回滚：
-- UPDATE timer_menu SET is_deleted = 1, update_time = NOW()
--  WHERE menu_code = 'PORTAL_TRANSACTIONS' AND is_deleted = 0;