package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.github.yulichang.base.MPJBaseServiceImpl
import com.gz.xg.domain.entity.StockCheckTag
import com.gz.xg.mapper.StockCheckTagMapper
import org.springframework.stereotype.Service

/**
 * 盘点条码明细底层服务
 */
@Service
class StockCheckTagPlusService : MPJBaseServiceImpl<StockCheckTagMapper, StockCheckTag>() {

    /**
     * 按主表ID查询盘点条码明细
     */
    fun listByPId(pId: String): List<StockCheckTag> {
        return list(
            LambdaQueryWrapper<StockCheckTag>()
                .eq(StockCheckTag::getPId, pId)
                .and { it.eq(StockCheckTag::getDeleted, 0).or().isNull(StockCheckTag::getDeleted) }
        )
    }

    /**
     * 按主表ID集合批量查询明细
     */
    fun listByPIds(pIds: List<String>): List<StockCheckTag> {
        if (pIds.isEmpty()) return emptyList()
        return list(
            LambdaQueryWrapper<StockCheckTag>()
                .`in`(StockCheckTag::getPId, pIds)
                .and { it.eq(StockCheckTag::getDeleted, 0).or().isNull(StockCheckTag::getDeleted) }
        )
    }

    /**
     * 按条码号集合查询明细
     */
    fun listByTagNos(tagNos: List<String>): List<StockCheckTag> {
        if (tagNos.isEmpty()) return emptyList()
        return list(
            LambdaQueryWrapper<StockCheckTag>()
                .`in`(StockCheckTag::getTagNo, tagNos)
                .and { it.eq(StockCheckTag::getDeleted, 0).or().isNull(StockCheckTag::getDeleted) }
        )
    }
}
