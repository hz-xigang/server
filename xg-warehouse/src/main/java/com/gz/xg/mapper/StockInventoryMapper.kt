package com.gz.xg.mapper

import com.baomidou.mybatisplus.core.mapper.BaseMapper
import com.gz.xg.domain.entity.StockInventory
import org.apache.ibatis.annotations.Mapper
import org.apache.ibatis.annotations.Param
import java.math.BigDecimal

@Mapper
interface StockInventoryMapper : BaseMapper<StockInventory> {

    fun sumQtyByProdOrderIdAndWarehouse(
        @Param("prodOrderId") prodOrderId: String,
        @Param("warehouseCode") warehouseCode: String
    ): BigDecimal?

    fun findByLocIdWithU8(@Param("locId") locId: String): List<Map<String, Any>>

}
