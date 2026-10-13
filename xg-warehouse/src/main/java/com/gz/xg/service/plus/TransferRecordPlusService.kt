package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.TransferRecord
import com.gz.xg.mapper.TransferRecordMapper
import org.springframework.stereotype.Service

@Service
class TransferRecordPlusService : ServiceImpl<TransferRecordMapper, TransferRecord>() {

    fun listByTransferOrderNo(transferOrderNo: String): List<TransferRecord> {
        if (transferOrderNo.isBlank()) return emptyList()
        val wrapper = LambdaQueryWrapper<TransferRecord>()
            .eq(TransferRecord::getTransferOrderNo, transferOrderNo)
            .eq(TransferRecord::getDeleted, 0)
        return this.list(wrapper)
    }

}
