-- =====================================================================
-- 电商平台分库建表脚本（MySQL 8.0+）
-- 一个微服务一个 schema，禁止跨库 JOIN；跨域数据通过接口获取或本地快照。
-- 执行：mysql -uroot -p < sql/schema.sql
-- =====================================================================

-- ---------------------------------------------------------------------
-- 统一账号（生产建议按服务拆分账号并最小授权）
-- ---------------------------------------------------------------------
CREATE USER IF NOT EXISTS 'mall'@'%' IDENTIFIED BY 'mall123456';

-- =====================================================================
-- 1. 用户库 mall_user
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mall_user DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE mall_user;

CREATE TABLE IF NOT EXISTS t_user (
    id          BIGINT       NOT NULL COMMENT '雪花 ID',
    username    VARCHAR(20)  NOT NULL COMMENT '登录名',
    password    VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
    phone       VARCHAR(20)  DEFAULT NULL,
    nickname    VARCHAR(30)  DEFAULT NULL,
    avatar      VARCHAR(255) DEFAULT NULL,
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 正常 0 禁用',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    UNIQUE KEY uk_phone (phone)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户';

CREATE TABLE IF NOT EXISTS t_user_address (
    id         BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    receiver   VARCHAR(20)  NOT NULL,
    phone      VARCHAR(20)  NOT NULL,
    province   VARCHAR(32)  NOT NULL,
    city       VARCHAR(32)  NOT NULL,
    district   VARCHAR(32)  NOT NULL,
    detail     VARCHAR(120) NOT NULL,
    is_default TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_user (user_id, is_default)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '收货地址';

-- =====================================================================
-- 2. 商品库 mall_product
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mall_product DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE mall_product;

CREATE TABLE IF NOT EXISTS t_category (
    id        BIGINT      NOT NULL,
    parent_id BIGINT      NOT NULL DEFAULT 0,
    name      VARCHAR(50) NOT NULL,
    sort      INT         NOT NULL DEFAULT 0,
    level     TINYINT     NOT NULL DEFAULT 1,
    status    TINYINT     NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    KEY idx_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '类目';

CREATE TABLE IF NOT EXISTS t_spu (
    id          BIGINT       NOT NULL,
    category_id BIGINT       NOT NULL,
    name        VARCHAR(120) NOT NULL,
    subtitle    VARCHAR(200) DEFAULT NULL,
    brand       VARCHAR(50)  DEFAULT NULL,
    main_image  VARCHAR(255) DEFAULT NULL,
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1 上架 0 下架',
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_category (category_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品 SPU';

CREATE TABLE IF NOT EXISTS t_sku (
    id         BIGINT        NOT NULL,
    spu_id     BIGINT        NOT NULL,
    title      VARCHAR(120)  NOT NULL,
    image      VARCHAR(255)  DEFAULT NULL,
    price      DECIMAL(12, 2) NOT NULL COMMENT '售价，订单以此为准做快照',
    specs      VARCHAR(500)  DEFAULT NULL COMMENT '规格 JSON',
    status     TINYINT       NOT NULL DEFAULT 1,
    created_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_spu (spu_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '商品 SKU（不含库存）';

-- =====================================================================
-- 3. 订单库 mall_order
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mall_order DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE mall_order;

CREATE TABLE IF NOT EXISTS t_order (
    id                BIGINT         NOT NULL,
    order_no          VARCHAR(40)    NOT NULL,
    user_id           BIGINT         NOT NULL,
    status            VARCHAR(32)    NOT NULL COMMENT 'PENDING_PAYMENT/PAID/SHIPPED/COMPLETED/CANCELLED/CLOSED',
    total_amount      DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '商品总额',
    freight_amount    DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    pay_amount        DECIMAL(12, 2) NOT NULL DEFAULT 0.00 COMMENT '应付 = 商品总额 + 运费',
    pay_type          VARCHAR(16)    DEFAULT NULL,
    pay_time          DATETIME       DEFAULT NULL,
    close_time        DATETIME       DEFAULT NULL,
    expire_time       DATETIME       DEFAULT NULL COMMENT '支付截止时间',
    receiver_name     VARCHAR(20)    NOT NULL,
    receiver_phone    VARCHAR(20)    NOT NULL,
    receiver_province VARCHAR(32)    NOT NULL,
    receiver_city     VARCHAR(32)    NOT NULL,
    receiver_district VARCHAR(32)    NOT NULL,
    receiver_detail   VARCHAR(120)   NOT NULL,
    remark            VARCHAR(200)   DEFAULT NULL,
    close_reason      VARCHAR(100)   DEFAULT NULL,
    created_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_user_status (user_id, status),
    KEY idx_status_expire (status, expire_time) COMMENT '超时关单扫描'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单主表';

CREATE TABLE IF NOT EXISTS t_order_item (
    id           BIGINT         NOT NULL,
    order_id     BIGINT         NOT NULL,
    order_no     VARCHAR(40)    NOT NULL,
    sku_id       BIGINT         NOT NULL,
    spu_id       BIGINT         DEFAULT NULL,
    sku_title    VARCHAR(120)   NOT NULL COMMENT '下单时标题快照',
    sku_image    VARCHAR(255)   DEFAULT NULL,
    price        DECIMAL(12, 2) NOT NULL COMMENT '下单时单价快照',
    quantity     INT            NOT NULL,
    total_amount DECIMAL(12, 2) NOT NULL,
    created_at   DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order (order_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单明细';

CREATE TABLE IF NOT EXISTS t_order_status_log (
    id          BIGINT      NOT NULL,
    order_no    VARCHAR(40) NOT NULL,
    from_status VARCHAR(32) DEFAULT NULL,
    to_status   VARCHAR(32) NOT NULL,
    operator    VARCHAR(64) DEFAULT NULL,
    reason      VARCHAR(200) DEFAULT NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_order (order_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '订单状态流水';

CREATE TABLE IF NOT EXISTS t_outbox_message (
    id            BIGINT       NOT NULL,
    topic         VARCHAR(64)  NOT NULL,
    biz_key       VARCHAR(64)  NOT NULL,
    payload       TEXT         NOT NULL,
    status        VARCHAR(16)  NOT NULL DEFAULT 'NEW' COMMENT 'NEW/SENT',
    retry_count   INT          NOT NULL DEFAULT 0,
    next_retry_at DATETIME     NOT NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_status_retry (status, next_retry_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '本地消息表（事务性发件箱）';

-- Seata AT 分支事务回滚日志（必须有，否则全局回滚失败）
CREATE TABLE IF NOT EXISTS undo_log (
    branch_id    BIGINT       NOT NULL,
    xid          VARCHAR(128) NOT NULL,
    context      VARCHAR(128) NOT NULL,
    rollback_info LONGBLOB    NOT NULL,
    log_status   INT          NOT NULL,
    log_created  DATETIME(6)  NOT NULL,
    log_modified DATETIME(6)  NOT NULL,
    ext          VARCHAR(100) DEFAULT NULL,
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- =====================================================================
-- 4. 库存库 mall_inventory
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mall_inventory DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE mall_inventory;

CREATE TABLE IF NOT EXISTS t_inventory (
    id              BIGINT   NOT NULL,
    sku_id          BIGINT   NOT NULL,
    total_stock     INT      NOT NULL DEFAULT 0,
    available_stock INT      NOT NULL DEFAULT 0,
    locked_stock    INT      NOT NULL DEFAULT 0,
    version         INT      NOT NULL DEFAULT 0,
    updated_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_sku (sku_id),
    CONSTRAINT ck_available CHECK (available_stock >= 0),
    CONSTRAINT ck_locked CHECK (locked_stock >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存';

CREATE TABLE IF NOT EXISTS t_stock_log (
    id         BIGINT      NOT NULL,
    order_no   VARCHAR(40) NOT NULL,
    sku_id     BIGINT      NOT NULL,
    quantity   INT         NOT NULL,
    type       VARCHAR(16) NOT NULL COMMENT 'DEDUCT/RELEASE',
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_biz (order_no, sku_id, type) COMMENT '幂等唯一键',
    KEY idx_sku (sku_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '库存流水';

CREATE TABLE IF NOT EXISTS undo_log (
    branch_id     BIGINT       NOT NULL,
    xid           VARCHAR(128) NOT NULL,
    context       VARCHAR(128) NOT NULL,
    rollback_info LONGBLOB     NOT NULL,
    log_status    INT          NOT NULL,
    log_created   DATETIME(6)  NOT NULL,
    log_modified  DATETIME(6)  NOT NULL,
    ext           VARCHAR(100) DEFAULT NULL,
    UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- =====================================================================
-- 5. 支付库 mall_payment
-- =====================================================================
CREATE DATABASE IF NOT EXISTS mall_payment DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE mall_payment;

CREATE TABLE IF NOT EXISTS t_payment (
    id            BIGINT         NOT NULL,
    payment_no    VARCHAR(40)    NOT NULL,
    order_no      VARCHAR(40)    NOT NULL,
    user_id       BIGINT         NOT NULL,
    amount        DECIMAL(12, 2) NOT NULL,
    channel       VARCHAR(16)    NOT NULL DEFAULT 'MOCK',
    status        VARCHAR(16)    NOT NULL DEFAULT 'UNPAID' COMMENT 'UNPAID/PAID/CLOSED',
    trade_no      VARCHAR(64)    DEFAULT NULL COMMENT '渠道交易号',
    notify_status TINYINT        NOT NULL DEFAULT 0 COMMENT '0 待通知订单 1 已通知',
    paid_at       DATETIME       DEFAULT NULL,
    created_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_no (payment_no),
    KEY idx_order (order_no),
    KEY idx_notify (status, notify_status) COMMENT '通知补偿扫描'
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '支付单';

-- =====================================================================
-- 6. 授权
-- =====================================================================
GRANT ALL PRIVILEGES ON mall_user.* TO 'mall'@'%';
GRANT ALL PRIVILEGES ON mall_product.* TO 'mall'@'%';
GRANT ALL PRIVILEGES ON mall_order.* TO 'mall'@'%';
GRANT ALL PRIVILEGES ON mall_inventory.* TO 'mall'@'%';
GRANT ALL PRIVILEGES ON mall_payment.* TO 'mall'@'%';
FLUSH PRIVILEGES;
