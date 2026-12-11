package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8StockTag
import com.gz.xg.mapper.U8StockTagMapper
import org.springframework.stereotype.Service

/**
 * U8 旧库存打标主表底层服务。
 */
@Service
class U8StockTagPlusService : ServiceImpl<U8StockTagMapper, U8StockTag>() {

    /**
     * 按打标流水号集合查询未删除的主表记录。
     */
    fun listActiveByTagNos(tagNos: Collection<String>): List<U8StockTag> {
        if (tagNos.isEmpty()) return emptyList()
        val wrapper = LambdaQueryWrapper<U8StockTag>()
            .`in`(U8StockTag::getTagNo, tagNos)
            .and { it.eq(U8StockTag::getDeleted, false).or().isNull(U8StockTag::getDeleted) }
        return list(wrapper)
    }
}
