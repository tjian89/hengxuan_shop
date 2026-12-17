package com.mall.inventory.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.mall.inventory.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {

    /** 扣减可用库存并转为锁定；返回 0 表示库存不足或未初始化。 */
    @Update("""
            UPDATE t_inventory
               SET available_stock = available_stock - #{quantity},
                   locked_stock = locked_stock + #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE sku_id = #{skuId}
               AND available_stock >= #{quantity}
            """)
    int deduct(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    /** 回补：锁定库存转回可用；返回 0 表示数据异常。 */
    @Update("""
            UPDATE t_inventory
               SET available_stock = available_stock + #{quantity},
                   locked_stock = locked_stock - #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE sku_id = #{skuId}
               AND locked_stock >= #{quantity}
            """)
    int release(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    @Update("""
            UPDATE t_inventory
               SET total_stock = total_stock + #{quantity},
                   available_stock = available_stock + #{quantity},
                   version = version + 1,
                   updated_at = NOW()
             WHERE sku_id = #{skuId}
            """)
    int increase(@Param("skuId") Long skuId, @Param("quantity") int quantity);
}
