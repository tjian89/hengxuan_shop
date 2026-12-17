# mall-cloud · 电商平台微服务系统

基于 **JDK 21 + Spring Boot 3.3.5 + Spring Cloud 2023 + Spring Cloud Alibaba + MySQL 8 + Redis 7** 的电商平台后端。
按业务域拆分为 7 个可独立部署的服务，覆盖 **用户、商品、购物车、订单、库存、支付** 全链路，并提供
网关统一鉴权、分布式事务、最终一致事件、幂等与补偿的落地实现。

---

## 1. 系统概览

| 维度 | 说明 |
|---|---|
| 架构风格 | 领域驱动的微服务（Database per Service），同步调用走内网 HTTP，异步事件走事务性发件箱 |
| 一致性 | 核心交易链路用 Seata AT 强一致；跨域通知用本地消息表 + 定时投递（最终一致）；全链路幂等 |
| 部署形态 | 无状态服务 + 集中式中间件；服务通过 Nacos 注册发现，网关按路径路由 |
| 目标容量 | 单服务 3 实例、峰值 2000 QPS 的量级（可通过分库分表与读写分离横向扩展） |
| 可观测 | 统一 `X-Trace-Id` 贯穿网关与所有服务日志，配合 Actuator 健康检查 |

---

## 2. 整体架构

```mermaid
graph TB
    Client[App / H5 / 小程序] --> GW[mall-gateway :8080<br/>路由 · JWT 验签 · 身份注入 · CORS]

    GW --> AUTH[mall-auth :8081<br/>登录/刷新/登出]
    GW --> USER[mall-user :8082<br/>注册/资料/地址]
    GW --> PROD[mall-product :8083<br/>类目/SPU/SKU]
    GW --> CART[mall-cart :8084<br/>购物车]
    GW --> ORDER[mall-order :8085<br/>订单编排]
    GW --> INV[mall-inventory :8086<br/>库存]
    GW --> PAY[mall-payment :8087<br/>支付单/回调]

    AUTH -->|Feign 校验凭证| USER
    CART -->|Feign 取 SKU 快照| PROD
    ORDER -->|Feign 地址校验| USER
    ORDER -->|Feign 价格快照| PROD
    ORDER -->|Feign 扣减/回补 库存| INV
    PAY -->|Feign 校验订单/回写支付结果| ORDER

    ORDER -.Seata AT 全局事务.-> INV
    ORDER --> OUTBOX[(t_outbox_message)]
    OUTBOX -.异步投递.-> MQ[(RocketMQ / 可替换)]

    AUTH --> REDIS[(Redis)]
    CART --> REDIS
    ORDER --> REDIS
    PROD --> REDIS

    USER --> DB1[(mall_user)]
    PROD --> DB2[(mall_product)]
    ORDER --> DB3[(mall_order)]
    INV --> DB4[(mall_inventory)]
    PAY --> DB5[(mall_payment)]

    NACOS[Nacos 注册/配置中心] --- GW
    NACOS --- AUTH
    NACOS --- USER
    NACOS --- PROD
    NACOS --- CART
    NACOS --- ORDER
    NACOS --- INV
    NACOS --- PAY
    SEATA[Seata TC :8091] --- ORDER
    SEATA --- INV
```

**分层职责**

| 层 | 组成 | 职责 |
|---|---|---|
| 接入层 | mall-gateway | 路由、JWT 验签、剥离伪造头、注入 `X-User-Id`、CORS、限流（预留 Sentinel） |
| 认证层 | mall-auth | 令牌签发/刷新/吊销；不落业务数据 |
| 领域层 | user / product / cart / order / inventory / payment | 各自独占数据库，只暴露 API |
| 基础层 | Nacos、MySQL、Redis、Seata TC、MQ | 注册配置、持久化、缓存、分布式事务协调、异步消息 |

---

## 3. 技术栈

| 组件 | 版本 | 用途 |
|---|---|---|
| JDK | 21（LTS） | 语言运行时；代码同时兼容 17，便于旧环境验证 |
| Spring Boot | 3.3.5 | 应用框架 |
| Spring Cloud | 2023.0.3 | Gateway / OpenFeign / LoadBalancer |
| Spring Cloud Alibaba | 2023.0.3.2 | Nacos 注册与配置 |
| MyBatis-Plus | 3.5.9 | ORM、分页、Lambda Wrapper、雪花 ID |
| MySQL | 8.4 | 业务数据存储（一服务一库） |
| Redis | 7.4 | 令牌刷新态、购物车、商品缓存、下单幂等令牌 |
| Seata | 2.0.0 | AT 模式分布式事务（订单 + 库存） |
| JJWT | 0.12.6 | JWT 签发与验签 |
| Lombok | 继承 Boot BOM | 减少样板代码 |

---

## 4. 服务划分与职责边界

| 服务 | 端口 | 独占数据 | 核心职责 | 明确不做 |
|---|---|---|---|---|
| mall-gateway | 8080 | 无 | 统一入口、鉴权、路由、链路 ID、CORS | 不写业务数据、不做业务校验 |
| mall-auth | 8081 | Redis（refresh token） | 登录、令牌签发与刷新、登出 | 不存用户资料、不校验业务权限 |
| mall-user | 8082 | mall_user | 注册、资料、收货地址、内部凭证校验 | 不签发令牌、不做下单校验 |
| mall-product | 8083 | mall_product | 类目/SPU/SKU 查询、商品详情缓存、SKU 快照 | 不管库存、不管价格结算 |
| mall-cart | 8084 | Redis（cart:{userId}） | 加购、改数量、删除、清空、失效标记 | 不锁库存、不冻结价格 |
| mall-order | 8085 | mall_order | 下单编排、算价、状态机、超时关单、事件发件箱 | 不直接操作库存表、不处理支付渠道 |
| mall-inventory | 8086 | mall_inventory | 可用库存扣减/回补、库存流水、库存查询 | 不管订单状态、不管商品上下架 |
| mall-payment | 8087 | mall_payment | 支付单创建、回调验签、通知订单与补偿 | 不改订单金额、不碰库存 |

**边界原则**

1. **数据私有**：任何服务不直连他人库；跨域数据通过接口或下单快照获得。
2. **写入口唯一**：库存只能由 mall-inventory 修改；订单状态只能由 mall-order 修改。
3. **快照优先**：订单保存 `sku_title/price/receiver_*` 快照，商品改价、用户改地址都不影响历史订单。
4. **内网隔离**：`/internal/**` 仅集群内可达（网关不做对外路由，生产用安全组/K8s NetworkPolicy 加固）。

---

## 5. 数据库设计

### 5.1 分库原则

- 一服务一 schema：`mall_user`、`mall_product`、`mall_order`、`mall_inventory`、`mall_payment`。
- 禁止跨库 JOIN / 跨库事务；需要聚合时由调用方组合或落快照。
- 主键统一 `BIGINT` 雪花 ID（MyBatis-Plus `ASSIGN_ID`），业务唯一键单独建 `uk_*`。
- 金额统一 `DECIMAL(12,2)`，Java 侧 `BigDecimal` + `HALF_UP`，禁止 double。
- 时间统一 `DATETIME`，应用时区 `Asia/Shanghai`。

### 5.2 表清单

| 库 | 表 | 说明 |
|---|---|---|
| mall_user | `t_user` | 用户，`password` 为 BCrypt 密文；`uk_username`、`uk_phone` |
| mall_user | `t_user_address` | 收货地址，`idx_user(user_id,is_default)`；同一用户仅一条默认 |
| mall_product | `t_category` / `t_spu` / `t_sku` | 类目、SPU、SKU；SKU 只存价格与规格，**不含库存** |
| mall_order | `t_order` | 订单主表，`uk_order_no`；`idx_status_expire` 支撑超时扫描 |
| mall_order | `t_order_item` | 明细，价格/标题快照 |
| mall_order | `t_order_status_log` | 状态流水，全量可审计 |
| mall_order | `t_outbox_message` | 事务性发件箱，`idx_status_retry` 支撑投递扫描 |
| mall_inventory | `t_inventory` | `uk_sku` 保证一 SKU 一行；`available+locked=total`；CHECK 约束防负库存 |
| mall_inventory | `t_stock_log` | 库存流水，**`uk_biz(order_no,sku_id,type)` 是幂等最终防线** |
| mall_payment | `t_payment` | 支付单，`uk_payment_no`；`idx_notify(status,notify_status)` 支撑通知补偿 |
| 订单库/库存库 | `undo_log` | Seata AT 回滚日志，缺失会导致全局回滚失败 |

### 5.3 关键设计说明

| 设计点 | 原因 |
|---|---|
| 订单与明细分表 | 明细行数远大于订单，分表后主表保持窄行，列表查询不回表 |
| 库存拆成 `available_stock` / `locked_stock` | 下单即锁定，未支付超时回补，避免"扣了减不回来" |
| `t_stock_log` 唯一键 | 网络重试、MQ 重复消费都可能重复调用扣减，唯一键让重复请求失败而非重复扣减 |
| 订单不加 `version` 乐观锁字段 | 状态流转一律用 `WHERE status = 旧状态` 的 CAS，语义更直接且天然幂等 |
| `t_outbox_message` 与业务同库 | 同库才能与业务写入共用本地事务，保证"业务成功 ⇒ 事件必达" |
| 购物车不落 MySQL | 高频读写、可丢失（弱一致），Redis Hash 足够；下单时以提交的 SKU 重新校验 |

---

## 6. 服务间交互

### 6.1 同步调用（OpenFeign）

| 调用方 | 被调方 | 接口 | 超时/失败处理 |
|---|---|---|---|
| mall-auth | mall-user | `POST /internal/users/verify` | FeignException → `50200 下游不可用`，不透传密码错误 |
| mall-order | mall-user | `GET /internal/users/{userId}/addresses/{id}` | 校验归属；失败即下单失败（不降级，避免脏地址） |
| mall-order | mall-product | `POST /internal/products/skus` | 取价格快照；失败即下单失败（不信任前端价格） |
| mall-order | mall-inventory | `POST /internal/inventory/deduct`、`/release` | 在 Seata 全局事务内；库存不足返回 `51001` 并整体回滚 |
| mall-cart | mall-product | `POST /internal/products/skus` | 展示降级为"商品已下架"标记，不阻塞整个购物车 |
| mall-payment | mall-order | `GET /internal/orders/{orderNo}`、`POST /{orderNo}/paid` | 通知失败记 `notify_status=0`，由定时任务补偿 |

调用约定：服务名即 Nacos 注册名，`lb://` 负载均衡；`/internal/**` 不做网关暴露。

### 6.2 异步事件（事务性发件箱）

| topic | 触发时机 | 消费方（建议） |
|---|---|---|
| `mall.order.created` | 下单成功提交后 | 营销（发券）、风控、数据仓 |
| `mall.order.paid` | 支付回调置为已支付 | 仓储发货、积分、消息推送 |
| `mall.order.closed` | 取消/超时关闭 | 库存对账、挽回营销 |

投递语义：**至少一次**；消费端必须按 `orderNo` 幂等。失败按 `2^n` 秒退避（上限 300s），
投递实现由 `DomainEventPublisher` 决定，默认打日志，接 RocketMQ 时替换 Bean 即可。

---

## 7. 接口设计

### 7.1 统一规范

- 响应体：`{"code":0,"message":"OK","data":{},"traceId":"..."}`，HTTP 状态码统一 200，业务码表达结果。
- 认证：`Authorization: Bearer <accessToken>`；网关验签后注入 `X-User-Id`、`X-User-Name`。
- 分页：`page`（从 1 开始）、`size`（上限 50）；返回 `{records,total,current,size}`。
- 幂等：下单携带 `submitToken`；支付回调以 `paymentNo` + 状态 CAS 幂等。
- 错误码分段：`40xxx` 客户端、`41xxx` 资源/账号、`50xxx` 服务端、`51xxx` 业务规则。

### 7.2 对外 API

| 方法 | 路径 | 说明 | 鉴权 |
|---|---|---|---|
| POST | `/api/auth/login` | 登录，返回 access/refresh token | 白名单 |
| POST | `/api/auth/refresh` | 刷新令牌（一次性，刷新即轮换） | 白名单 |
| POST | `/api/auth/logout` | 吊销 refresh token | 需要 |
| POST | `/api/users/register` | 注册 | 白名单 |
| GET | `/api/users/me` | 当前用户资料 | 需要 |
| GET/POST | `/api/users/me/addresses` | 地址列表/新增 | 需要 |
| POST | `/api/users/me/addresses/{id}/default` | 设为默认地址 | 需要 |
| DELETE | `/api/users/me/addresses/{id}` | 删除地址 | 需要 |
| GET | `/api/products/{spuId}` | 商品详情（SPU+SKU，带缓存） | 匿名可访问 |
| GET | `/api/products` | 商品分页（categoryId 可选） | 匿名可访问 |
| GET | `/api/inventory/{skuId}` | 库存查询 | 匿名可访问 |
| GET | `/api/cart` | 购物车（含失效标记与小计） | 需要 |
| POST | `/api/cart/items` | 加购 | 需要 |
| PUT | `/api/cart/items/{skuId}` | 改数量 | 需要 |
| DELETE | `/api/cart/items/{skuId}` / `/api/cart` | 删除单项 / 清空 | 需要 |
| GET | `/api/orders/submit-token` | 获取一次性提交令牌 | 需要 |
| POST | `/api/orders` | 下单 | 需要 |
| GET | `/api/orders/{orderNo}` | 订单详情 | 需要（校验归属） |
| GET | `/api/orders` | 我的订单分页 | 需要 |
| POST | `/api/orders/{orderNo}/cancel` | 取消待支付订单 | 需要 |
| POST | `/api/payments` | 创建支付单，返回收银台参数 | 需要 |
| GET | `/api/payments/{paymentNo}` | 支付状态查询 | 需要 |
| POST | `/api/payments/callback` | 渠道异步回调（HMAC 验签） | 白名单+验签 |
| POST | `/api/payments/mock-pay` | **Demo 模拟支付，生产删除** | 需要 |

### 7.3 内网 API

| 方法 | 路径 | 调用方 |
|---|---|---|
| POST | `/internal/users/verify` | mall-auth |
| GET | `/internal/users/{userId}/addresses/{addressId}` | mall-order |
| POST | `/internal/products/skus` | mall-order、mall-cart |
| POST | `/internal/inventory/deduct` `/release` `/init` | mall-order / 后台 |
| GET | `/internal/orders/{orderNo}` | mall-payment |
| POST | `/internal/orders/{orderNo}/paid` `/close` | mall-payment / 运维补偿 |

---

## 8. 关键业务流程

### 8.1 下单（强一致 + 幂等）

```mermaid
sequenceDiagram
    participant C as 客户端
    participant G as Gateway
    participant O as mall-order
    participant U as mall-user
    participant P as mall-product
    participant I as mall-inventory
    participant R as Redis

    C->>G: POST /api/orders (submitToken)
    G->>O: 转发 + X-User-Id
    O->>R: SETNX idem:{userId}:{token}
    alt 已存在且已生成订单
        O-->>C: 返回同一笔订单（幂等）
    end
    O->>U: 查询收货地址（归属校验）
    O->>P: 批量取 SKU 快照
    O->>O: 服务端算价 + 运费 + 生成订单号
    Note over O: Seata 全局事务开启
    O->>O: 写 t_order / t_order_item / 状态流水 / outbox
    O->>I: deduct(orderNo, items)
    I->>I: 条件 UPDATE + 写库存流水（唯一键幂等）
    alt 库存不足
        I-->>O: 51001
        O->>O: 全局回滚（订单不落库）
        O-->>C: 库存不足
    else 全部成功
        O-->>C: orderNo + payAmount + expireTime
    end
    Note over O: 提交后 outbox 异步投递 mall.order.created
```

要点：

1. `submitToken` 由结算页申请，Redis `SETNX` + 10 分钟 TTL；重复提交直接返回首单结果。
2. 金额只信任商品服务的 SKU 价格，前端传入的价格一律忽略。
3. 扣库存与订单落库在同一全局事务中，**不会出现"订单成功但没扣库存"**。
4. 订单号 = `O + yyyyMMddHHmmss + 雪花后 7 位`，全局唯一且可按时间排序。

### 8.2 支付回调（幂等 + 补偿）

```mermaid
sequenceDiagram
    participant C as 客户端
    participant PAY as mall-payment
    participant O as mall-order
    participant CH as 支付渠道

    C->>PAY: POST /api/payments {orderNo}
    PAY->>O: GET /internal/orders/{orderNo}
    PAY->>PAY: 落 t_payment (UNPAID, amount=订单应付)
    PAY-->>C: paymentNo + payUrl
    CH->>PAY: POST /api/payments/callback (paymentNo, tradeNo, amount, sign)
    PAY->>PAY: HMAC-SHA256 验签 + 金额比对
    PAY->>PAY: CAS: UNPAID -> PAID (notify_status=0)
    PAY->>O: POST /internal/orders/{orderNo}/paid
    alt 订单服务不可用
        PAY->>PAY: 保持 notify_status=0
        Note over PAY: 定时任务每 10s 重试通知
    end
    O-->>PAY: OK（订单 PAID + outbox 事件）
```

要点：回调先落支付单再通知订单；订单侧 `markPaid` 幂等（已 PAID 直接返回），
因此"重复回调 / 重复补偿"都不会重复加钱或重复发货。

### 8.3 超时关单

`OrderTimeoutScheduler` 每 60s 扫描 `status='PENDING_PAYMENT' AND expire_time < now()`（走 `idx_status_expire`），
逐笔调用 `closeExpired`：CAS 置为 `CLOSED` + 调库存 `release`，两者同属全局事务。
多实例部署时由"状态 CAS + 库存流水唯一键"保证重复执行无副作用（也可叠加分布式锁或 XXL-JOB 分片）。

### 8.4 取消订单

仅 `PENDING_PAYMENT` 可取消；校验订单归属 → CAS 置 `CANCELLED` → 回补库存 → 写状态流水与事件。
已支付订单不允许直接关闭（需走退款流程，当前版本明确返回 `51201`）。

### 8.5 库存并发控制

```sql
UPDATE t_inventory
   SET available_stock = available_stock - #{qty},
       locked_stock = locked_stock + #{qty},
       version = version + 1
 WHERE sku_id = #{skuId}
   AND available_stock >= #{qty}
```

- 单条 SQL 完成"判断 + 扣减"，依赖 InnoDB 行锁，避免"先查后改"的丢失更新。
- 返回 0 行即区分"未初始化"与"库存不足"，给出可读错误。
- 不使用 `SELECT ... FOR UPDATE` 预锁，减少热点行持有时间。

---

## 9. 数据一致性方案

### 9.1 分级策略

| 场景 | 强度 | 方案 | 代码位置 |
|---|---|---|---|
| 订单落库 + 扣库存 + 回补库存 | 强一致 | Seata AT 全局事务 | `OrderService#create/cancel/closeExpired`、`InventoryService` |
| 支付成功后通知订单 | 最终一致 | 本地 `notify_status` + 定时补偿 | `PaymentService#retryNotify` |
| 订单事件下游（营销/仓储/积分） | 最终一致 | 事务性发件箱 + 至少一次投递 | `OutboxService` |
| 商品详情缓存 | 弱一致 | Cache-Aside + 空值缓存 + TTL 抖动 | `ProductService#detail` |
| 购物车 | 可丢失 | Redis Hash + 30 天 TTL | `CartService` |

### 9.2 Seata AT 落地要点

1. 订单库、库存库都必须有 `undo_log` 表（2.0 版本无自增主键）。
2. 分支事务方法必须是**本地事务**（`@Transactional`），且幂等 —— AT 回滚依赖 undo_log 反向 SQL，
   业务唯一键（`t_stock_log.uk_biz`）可防止"回滚后重试造成二次扣减"。
3. 全局事务内**不要做远程非 DB 操作**（发短信、调渠道），否则提交前副作用无法回滚；
   本项目把事件写入 outbox 表，投递在事务外异步执行。
4. 空回滚 / 悬挂：库存扣减先查流水，回补要求"有扣减记录且未回补"，天然防御空回滚与悬挂。
5. 性能：AT 只在必要的写链路开启；读接口、支付回调（单库）都不加全局事务。

### 9.3 幂等清单

| 环节 | 幂等键 | 实现 |
|---|---|---|
| 下单 | `userId + submitToken` | Redis SETNX + 已生成订单回查 |
| 库存扣减/回补 | `orderNo + skuId + type` | 唯一索引 + 先查流水 |
| 订单状态流转 | `orderNo + 旧状态` | 条件 UPDATE（CAS） |
| 支付回调 | `paymentNo` | 状态 CAS + 已支付直接返回 |
| 通知订单 | `notify_status` | 成功后置 1，失败定时重试 |
| 事件消费 | `orderNo` | 消费侧按业务键去重（约定） |

### 9.4 对账与补偿

- 支付对账：按日拉渠道账单与 `t_payment` 比对，差异单人工/自动冲正。
- 库存对账：`t_inventory.locked_stock` 与"未完结订单明细"汇总比对，异常自动生成盘点任务。
- 事件堆积：`t_outbox_message` 中 `status='NEW' AND retry_count>5` 告警。

---

## 10. 异常处理

| 层次 | 手段 | 说明 |
|---|---|---|
| 参数 | Bean Validation + 全局异常处理 | 统一 `40000`，返回字段级错误信息 |
| 业务 | `BizException(ErrorCode)` | HTTP 200 + 业务码，前端按码提示，不打堆栈 |
| 数据 | `DuplicateKeyException` → `40900/40901` | 唯一键冲突即幂等命中 |
| 下游 | Feign 超时/异常 → `50200` | 明确提示"稍后重试"，不吞异常 |
| 未知 | `Exception` → `50000` + error 日志 | 携带 traceId 便于定位 |
| 链路 | `X-Trace-Id` + MDC | 网关生成，全链路日志可串 |

生产增强（本项目已留出接入点）：Sentinel 做接口级 QPS 限流与熔断降级、Feign 重试仅对幂等 GET 开启、
Hystrix/Sentinel 线程池隔离、统一告警（错误率、P99、库存不足率、outbox 积压）。

---

## 11. 项目目录结构

```text
mall-cloud/
├── pom.xml                        # 父 POM：版本管理、编译插件、repackage 开关
├── docker-compose.yml             # MySQL / Redis / Nacos / Seata
├── build/settings.xml             # 国内镜像（可选）
├── sql/
│   ├── 01-schema.sql              # 分库建表 + undo_log + 授权
│   └── 02-data.sql                # 商品与库存演示数据
│
├── mall-common/                   # 公共内核（无业务）
│   └── com.mall.common
│       ├── result/                # Result、PageResult、ErrorCode、BizException
│       ├── security/              # JwtUtils、LoginUser、UserContext
│       ├── web/                   # 全局异常、TraceId 过滤器、身份拦截器、请求头常量
│       └── trace/                 # TraceIds
│
├── mall-api/                      # 服务契约（Feign + DTO），无实现
│   └── com.mall.api
│       ├── client/                # ProductApi、InventoryApi、UserApi、OrderApi
│       └── dto/                   # SkuDTO、StockChangeRequest、OrderBriefDTO...
│
├── mall-gateway/                  # 网关
│   └── filter/AuthGlobalFilter    # 白名单、JWT 验签、注入身份、traceId
│
├── mall-auth/                     # 认证
│   ├── config/JwtProperties
│   ├── service/AuthService        # 登录、刷新轮换、登出
│   └── controller/AuthController
│
├── mall-user/                     # 用户
│   ├── entity/ mapper/
│   ├── service/UserService        # 注册、BCrypt 校验
│   ├── service/AddressService     # 地址 CRUD、默认地址、下单快照
│   └── controller/                # 对外 + /internal/**
│
├── mall-product/                  # 商品
│   ├── service/ProductService     # Cache-Aside、防穿透、防雪崩、SKU 快照
│   └── controller/
│
├── mall-cart/                     # 购物车
│   ├── service/CartService        # Redis Hash，失效商品标记
│   └── controller/
│
├── mall-order/                    # 订单（核心）
│   ├── enums/OrderStatus          # 状态机 + 合法迁移表
│   ├── service/OrderService       # 下单、支付回写、取消、关单、CAS、Seata
│   ├── service/OutboxService      # 事务性发件箱 + 退避重试
│   ├── task/OrderTimeoutScheduler # 超时关单扫描
│   ├── mq/DomainEventPublisher    # 事件出口（可替换 RocketMQ）
│   └── controller/                # 对外 + /internal/**
│
├── mall-inventory/                # 库存
│   ├── mapper/InventoryMapper     # 条件 UPDATE 扣减/回补
│   └── service/InventoryService   # 幂等流水、库存初始化
│
└── mall-payment/                  # 支付
    ├── service/PaymentService     # 支付单、验签、CAS、通知补偿
    └── controller/PaymentController
```

---

## 12. 本地运行

```bash
# 1. 启动中间件（MySQL 首次启动会自动执行 sql/*.sql）
docker compose up -d

# 2. 编译（本机 JDK 21）
mvn clean package -DskipTests

# 3. 启动顺序：gateway 可最后启动
java -jar mall-user/target/mall-user-1.0.0.jar
java -jar mall-product/target/mall-product-1.0.0.jar
java -jar mall-cart/target/mall-cart-1.0.0.jar
java -jar mall-inventory/target/mall-inventory-1.0.0.jar
java -jar mall-order/target/mall-order-1.0.0.jar
java -jar mall-payment/target/mall-payment-1.0.0.jar
java -jar mall-auth/target/mall-auth-1.0.0.jar
java -jar mall-gateway/target/mall-gateway-1.0.0.jar

# 无 Seata 环境时先关闭全局事务（仅调试）
# java -jar mall-order/target/mall-order-1.0.0.jar --seata.enabled=false
# java -jar mall-inventory/target/mall-inventory-1.0.0.jar --seata.enabled=false
```

全链路验证（网关 8080）：

```bash
# 注册 → 登录
curl -X POST localhost:8080/api/users/register -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"passw0rd123","phone":"13800000001","nickname":"Alice"}'

TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"passw0rd123"}' | sed -E 's/.*"accessToken":"([^"]+)".*/\1/')
AUTH="Authorization: Bearer $TOKEN"

# 加购 → 取提交令牌 → 下单
curl -X POST localhost:8080/api/cart/items -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"skuId":2001,"quantity":1}'

ADDR=$(curl -s -X POST localhost:8080/api/users/me/addresses -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"receiver":"张三","phone":"13800000001","province":"浙江省","city":"杭州市","district":"西湖区","detail":"文三路 1 号"}' \
  | sed -E 's/.*"data":([0-9]+).*/\1/')

SUBMIT=$(curl -s localhost:8080/api/orders/submit-token -H "$AUTH" | sed -E 's/.*"data":"([^"]+)".*/\1/')
ORDER=$(curl -s -X POST localhost:8080/api/orders -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"addressId\":$ADDR,\"items\":[{\"skuId\":2001,\"quantity\":1}],\"remark\":\"尽快发货\",\"submitToken\":\"$SUBMIT\"}" \
  | sed -E 's/.*"orderNo":"([^"]+)".*/\1/')

# 支付并模拟渠道回调
PAY=$(curl -s -X POST localhost:8080/api/payments -H "$AUTH" -H 'Content-Type: application/json' \
  -d "{\"orderNo\":\"$ORDER\",\"channel\":\"MOCK\"}" | sed -E 's/.*"paymentNo":"([^"]+)".*/\1/')
curl -X POST "localhost:8080/api/payments/mock-pay?paymentNo=$PAY" -H "$AUTH"

# 验单
curl localhost:8080/api/orders/$ORDER -H "$AUTH"
```

> 本机无 JDK 21 时可用 `mvn -Djava.version=17 clean package -DskipTests` 兼容编译（pom 默认发布目标为 21）。

---

## 13. 生产化待办

1. **配置中心**：把各服务 `application.yml` 迁到 Nacos Config，密钥走 KMS/环境变量。
2. **限流熔断**：接入 Sentinel（网关流控 + 服务级熔断），慢调用比例与异常比例双阈值。
3. **消息中间件**：`DomainEventPublisher` 换 RocketMQ 实现，开事务消息/顺序消息，消费侧幂等表。
4. **数据规模**：订单按 `user_id` 分片、历史订单归档；库存热点 SKU 用 Redis 预扣 + 异步落库。
5. **高可用**：Seata TC 集群 + DB 存储模式；Nacos 三节点；MySQL 主从/半同步。
6. **可观测**：Micrometer + Prometheus + Grafana，traceId 接入 SkyWalking/OTel。
7. **安全**：`/internal/**` 网络隔离 + 内部调用签名、密码策略、敏感字段脱敏、回调 IP 白名单。
