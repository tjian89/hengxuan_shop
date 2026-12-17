-- =====================================================================
-- 演示数据（商品 + 库存）。用户请通过 /api/users/register 注册，密码用 BCrypt 加密存储。
-- =====================================================================
USE mall_product;

INSERT IGNORE INTO t_category (id, parent_id, name, sort, level, status) VALUES
    (1, 0, '手机数码', 1, 1, 1),
    (2, 0, '电脑办公', 2, 1, 1);

INSERT IGNORE INTO t_spu (id, category_id, name, subtitle, brand, main_image, status) VALUES
    (1001, 1, '星辰 X1 智能手机', '6.7 英寸 · 旗舰影像 · 5000mAh', '星辰', 'https://cdn.example.com/spu/1001.jpg', 1),
    (1002, 2, '远航 14 轻薄本', '14 英寸 2.8K · 32G+1T', '远航', 'https://cdn.example.com/spu/1002.jpg', 1);

INSERT IGNORE INTO t_sku (id, spu_id, title, image, price, specs, status) VALUES
    (2001, 1001, '星辰 X1 12G+256G 曜石黑', 'https://cdn.example.com/sku/2001.jpg', 3999.00, '{"颜色":"曜石黑","容量":"256G"}', 1),
    (2002, 1001, '星辰 X1 12G+512G 星河银', 'https://cdn.example.com/sku/2002.jpg', 4599.00, '{"颜色":"星河银","容量":"512G"}', 1),
    (2003, 1002, '远航 14 32G+1T 深空灰', 'https://cdn.example.com/sku/2003.jpg', 6299.00, '{"颜色":"深空灰","内存":"32G"}', 1);

USE mall_inventory;

INSERT IGNORE INTO t_inventory (id, sku_id, total_stock, available_stock, locked_stock, version) VALUES
    (3001, 2001, 100, 100, 0, 0),
    (3002, 2002, 50, 50, 0, 0),
    (3003, 2003, 30, 30, 0, 0);
