package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8Stock
import com.gz.xg.mapper.U8StockMapper
import org.springframework.stereotype.Service

/**
 * 用友旧库存底层数据服务。
 */
@Service
class U8StockPlusService : ServiceImpl<U8StockMapper, U8Stock>() {

    /**
     * 按存货编码与库位编码批量查询未删除的旧库存记录。
     */
    fun listActiveByCodes(inventoryCodes: Collection<String>, locCodes: Collection<String>): List<U8Stock> {
        if (inventoryCodes.isEmpty() || locCodes.isEmpty()) return emptyList()
        val wrapper = LambdaQueryWrapper<U8Stock>()
            .`in`(U8Stock::getInventoryCode, inventoryCodes)
            .`in`(U8Stock::getLocCode, locCodes)
            .and { it.eq(U8Stock::getDeleted, false).or().isNull(U8Stock::getDeleted) }
        return list(wrapper)
    }
}
