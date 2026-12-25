package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8StockTagDetail
import com.gz.xg.mapper.U8StockTagDetailMapper
import org.springframework.stereotype.Service
import java.math.BigDecimal

/**
 * U8 旧库存打标明细表底层服务。
 */
@Service
class U8StockTagDetailPlusService : ServiceImpl<U8StockTagDetailMapper, U8StockTagDetail>() {

    /**
     * 统计指定 U8Stock ID 列表当前未删除打标明细的累计数量。
     */
    fun sumActiveQtyByU8StockIds(u8StockIds: Collection<String>): Map<String, BigDecimal> {
        if (u8StockIds.isEmpty()) return emptyMap()
        val wrapper = LambdaQueryWrapper<U8StockTagDetail>()
            .`in`(U8StockTagDetail::getU8StockId, u8StockIds)
            .and { it.eq(U8StockTagDetail::getDeleted, false).or().isNull(U8StockTagDetail::getDeleted) }
        return list(wrapper)
            .groupBy { it.u8StockId }
            .mapValues { (_, details) ->
                details.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.qty ?: BigDecimal.ZERO) }
            }
    }

    /**
     * 按主表 ID 集合查询未删除的打标明细。
     */
    fun listActiveByTagIds(tagIds: Collection<String>): List<U8StockTagDetail> {
        if (tagIds.isEmpty()) return emptyList()
        val wrapper = LambdaQueryWrapper<U8StockTagDetail>()
            .`in`(U8StockTagDetail::getTagId, tagIds)
            .and { it.eq(U8StockTagDetail::getDeleted, false).or().isNull(U8StockTagDetail::getDeleted) }
        return list(wrapper)
    }

    /**
     * 按 ERP 单号模糊查询未删除明细对应的主表 ID 集合。
     */
    fun listActiveTagIdsByErpOrderNo(erpOrderNo: String): Set<String> {
        val cleanOrderNo = erpOrderNo.trim()
        if (cleanOrderNo.isBlank()) return emptySet()
        val wrapper = LambdaQueryWrapper<U8StockTagDetail>()
            .select(U8StockTagDetail::getTagId)
            .like(U8StockTagDetail::getErpOrderNo, cleanOrderNo)
            .and { it.eq(U8StockTagDetail::getDeleted, false).or().isNull(U8StockTagDetail::getDeleted) }
        return list(wrapper).mapNotNull { it.tagId }.toSet()
    }
}
