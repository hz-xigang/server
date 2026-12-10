package com.gz.xg.service.plus

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.gz.xg.domain.entity.U8StockTag
import com.gz.xg.mapper.U8StockTagMapper
import org.springframework.stereotype.Service

/**
 * U8 旧库存打标主表底层服务。
 */
@Service
class U8StockTagPlusService : ServiceImpl<U8StockTagMapper, U8StockTag>()
