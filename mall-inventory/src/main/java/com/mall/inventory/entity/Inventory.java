package com.mall.inventory.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存主表。available + locked = total，所有扣减都在 SQL 层做条件更新（available_stock >= qty），
 * 由 MySQL 行锁保证并发安全，避免"先查后改"的丢失更新。
 */
@Data
@TableName("t_inventory")
public class Inventory {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long skuId;
    private Integer totalStock;
    private Integer availableStock;
    private Integer lockedStock;
    private Integer version;
    private LocalDateTime updatedAt;
}
