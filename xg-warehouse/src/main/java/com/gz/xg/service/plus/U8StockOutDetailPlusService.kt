package com.gz.xg.service.plus

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8StockOutDetail
import com.gz.xg.mapper.U8StockOutDetailMapper
import org.springframework.stereotype.Service

/**
 * U8 旧库存出库明细表底层服务。
 */
@Service
class U8StockOutDetailPlusService : ServiceImpl<U8StockOutDetailMapper, U8StockOutDetail>()
