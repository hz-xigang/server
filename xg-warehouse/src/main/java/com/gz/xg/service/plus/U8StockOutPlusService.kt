package com.gz.xg.service.plus

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8StockOut
import com.gz.xg.mapper.U8StockOutMapper
import org.springframework.stereotype.Service

/**
 * U8 旧库存出库主表底层服务。
 */
@Service
class U8StockOutPlusService : ServiceImpl<U8StockOutMapper, U8StockOut>()
