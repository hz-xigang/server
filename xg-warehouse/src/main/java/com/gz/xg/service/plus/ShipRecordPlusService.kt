package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.ShipRecord
import com.gz.xg.mapper.ShipRecordMapper
import org.springframework.stereotype.Service

@Service
class ShipRecordPlusService : ServiceImpl<ShipRecordMapper, ShipRecord>() {

    fun listByShipOrder(shipOrder: String): List<ShipRecord> {
        if (shipOrder.isBlank()) return emptyList()
        val wrapper = LambdaQueryWrapper<ShipRecord>()
            .eq(ShipRecord::getShipOrder, shipOrder)
            .eq(ShipRecord::getDeleted, 0)
        return this.list(wrapper)
    }

}
