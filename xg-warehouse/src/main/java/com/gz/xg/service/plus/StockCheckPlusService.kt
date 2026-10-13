package com.gz.xg.service.plus

import com.github.yulichang.base.MPJBaseServiceImpl
import com.gz.xg.domain.entity.StockCheck
import com.gz.xg.mapper.StockCheckMapper
import org.springframework.stereotype.Service

/**
 * 盘点单主表底层服务
 */
@Service
class StockCheckPlusService : MPJBaseServiceImpl<StockCheckMapper, StockCheck>()
