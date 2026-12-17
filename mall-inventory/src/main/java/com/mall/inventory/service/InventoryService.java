package com.mall.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mall.api.dto.StockChangeRequest;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.inventory.entity.Inventory;
import com.mall.inventory.entity.StockLog;
import com.mall.inventory.mapper.InventoryMapper;
import com.mall.inventory.mapper.StockLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 库存扣减/回补。
 *
 * 并发与幂等：
 * - 单 SKU 用条件 UPDATE（available_stock >= qty）原子扣减，无需 SELECT ... FOR UPDATE；
 * - 流水唯一索引兜底幂等，重复调用直接跳过；
 * - 作为 Seata AT 的 RM，本地事务提交后由 TC 记录 undo_log，全局回滚时自动补偿。
 */
@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryMapper inventoryMapper;
    private final StockLogMapper stockLogMapper;

    public InventoryService(InventoryMapper inventoryMapper, StockLogMapper stockLogMapper) {
        this.inventoryMapper = inventoryMapper;
        this.stockLogMapper = stockLogMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deduct(StockChangeRequest request) {
        validate(request);
        for (StockChangeRequest.StockItem item : request.items()) {
            if (logApplied(request.orderNo(), item.skuId(), StockLog.TYPE_DEDUCT)) {
                log.info("[inventory] 重复扣减已忽略 orderNo={} skuId={}", request.orderNo(), item.skuId());
                continue;
            }
            int rows = inventoryMapper.deduct(item.skuId(), item.quantity());
            if (rows == 0) {
                Inventory inventory = findBySku(item.skuId());
                if (inventory == null) {
                    throw new BizException(ErrorCode.STOCK_NOT_INITIALIZED,
                            "商品库存未初始化: skuId=" + item.skuId());
                }
                throw new BizException(ErrorCode.STOCK_NOT_ENOUGH,
                        "商品库存不足: skuId=" + item.skuId() + ", 剩余=" + inventory.getAvailableStock());
            }
            writeLog(request.orderNo(), item.skuId(), item.quantity(), StockLog.TYPE_DEDUCT);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void release(StockChangeRequest request) {
        validate(request);
        for (StockChangeRequest.StockItem item : request.items()) {
            if (!logApplied(request.orderNo(), item.skuId(), StockLog.TYPE_DEDUCT)) {
                log.info("[inventory] 无扣减记录，跳过回补 orderNo={} skuId={}", request.orderNo(), item.skuId());
                continue;
            }
            if (logApplied(request.orderNo(), item.skuId(), StockLog.TYPE_RELEASE)) {
                log.info("[inventory] 重复回补已忽略 orderNo={} skuId={}", request.orderNo(), item.skuId());
                continue;
            }
            int rows = inventoryMapper.release(item.skuId(), item.quantity());
            if (rows == 0) {
                throw new BizException(ErrorCode.DATA_CONFLICT,
                        "库存回补异常: skuId=" + item.skuId() + " 锁定库存不足");
            }
            writeLog(request.orderNo(), item.skuId(), item.quantity(), StockLog.TYPE_RELEASE);
        }
    }

    /** 初始化/补货：库存服务是库存数据的唯一写入口。 */
    @Transactional(rollbackFor = Exception.class)
    public void init(Long skuId, int quantity) {
        if (quantity <= 0) {
            throw new BizException(ErrorCode.PARAM_INVALID, "数量必须大于 0");
        }
        Inventory inventory = findBySku(skuId);
        if (inventory == null) {
            Inventory entity = new Inventory();
            entity.setSkuId(skuId);
            entity.setTotalStock(quantity);
            entity.setAvailableStock(quantity);
            entity.setLockedStock(0);
            entity.setVersion(0);
            entity.setUpdatedAt(LocalDateTime.now());
            inventoryMapper.insert(entity);
            return;
        }
        inventoryMapper.increase(skuId, quantity);
    }

    public Inventory findBySku(Long skuId) {
        return inventoryMapper.selectOne(Wrappers.<Inventory>lambdaQuery()
                .eq(Inventory::getSkuId, skuId).last("limit 1"));
    }

    private boolean logApplied(String orderNo, Long skuId, String type) {
        return stockLogMapper.exists(Wrappers.<StockLog>lambdaQuery()
                .eq(StockLog::getOrderNo, orderNo)
                .eq(StockLog::getSkuId, skuId)
                .eq(StockLog::getType, type));
    }

    private void writeLog(String orderNo, Long skuId, int quantity, String type) {
        StockLog stockLog = new StockLog();
        stockLog.setOrderNo(orderNo);
        stockLog.setSkuId(skuId);
        stockLog.setQuantity(quantity);
        stockLog.setType(type);
        stockLog.setCreatedAt(LocalDateTime.now());
        stockLogMapper.insert(stockLog);
    }

    private void validate(StockChangeRequest request) {
        if (request == null || request.orderNo() == null || request.orderNo().isBlank()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "orderNo 不能为空");
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "库存变更明细不能为空");
        }
        for (StockChangeRequest.StockItem item : request.items()) {
            if (item.skuId() == null || item.quantity() == null || item.quantity() <= 0) {
                throw new BizException(ErrorCode.PARAM_INVALID, "库存变更明细不合法");
            }
        }
    }
}
