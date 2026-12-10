package com.gz.xg.service

import com.gz.xg.UserContext
import com.gz.xg.base.BaseService
import com.gz.xg.domain.entity.U8StockTag
import com.gz.xg.domain.entity.U8StockTagDetail
import com.gz.xg.domain.req.AddU8StockTagReq
import com.gz.xg.exception.WebException
import com.gz.xg.service.plus.U8StockPlusService
import com.gz.xg.service.plus.U8StockTagDetailPlusService
import com.gz.xg.service.plus.U8StockTagPlusService
import com.gz.xg.util.IdUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.LocalDateTime

/**
 * U8 旧库存打标业务服务。
 */
@Service
class U8StockTagService(
    private val plusService: U8StockTagPlusService,
    private val detailPlusService: U8StockTagDetailPlusService,
    private val u8StockPlusService: U8StockPlusService,
    private val sysSequenceService: SysSequenceService,
    private val transactionManager: PlatformTransactionManager
) : BaseService() {

    /**
     * 新增 U8 打标单（仅记录主/明细数据，不扣减 U8Stock，也不入库到 StockInventory）。
     * 校验同一 U8Stock 累计打标数量不大于其库存数量。
     */
    fun add(req: AddU8StockTagReq): Map<String, Any> {
        if (req.items.isEmpty()) {
            throw WebException("打标明细不能为空")
        }

        val mergedQtyByStockId = linkedMapOf<String, BigDecimal>()
        for ((index, item) in req.items.withIndex()) {
            val stockId = item.u8StockId.trim()
            if (stockId.isBlank()) {
                throw WebException("第${index + 1}行u8StockId不能为空")
            }
            if (item.qty <= BigDecimal.ZERO) {
                throw WebException("第${index + 1}行数量必须大于0")
            }
            mergedQtyByStockId[stockId] = (mergedQtyByStockId[stockId] ?: BigDecimal.ZERO).add(item.qty)
        }

        val stockIds = mergedQtyByStockId.keys.toList()
        val u8StockMap = u8StockPlusService.listByIds(stockIds)
            .filter { it.deleted == null || it.deleted == false }
            .associateBy { it.id }

        for (stockId in stockIds) {
            if (!u8StockMap.containsKey(stockId)) {
                throw WebException("旧库存记录【$stockId】不存在或已删除")
            }
        }

        val usedQtyMap = detailPlusService.sumActiveQtyByU8StockIds(stockIds)
        var totalQty = BigDecimal.ZERO
        for ((stockId, addQty) in mergedQtyByStockId) {
            val u8Stock = u8StockMap.getValue(stockId)
            val stockQty = u8Stock.qty ?: BigDecimal.ZERO
            val usedQty = usedQtyMap[stockId] ?: BigDecimal.ZERO
            val totalAfter = usedQty.add(addQty)
            if (totalAfter > stockQty) {
                throw WebException(
                    "旧库存【${u8Stock.inventoryCode} / ${u8Stock.locCode}】打标累计数量(${totalAfter})不能大于库存数量(${stockQty})"
                )
            }
            totalQty = totalQty.add(addQty)
        }

        val tagId = IdUtil.generateId()
        val tagNo = sysSequenceService.generateU8StockTag()
        val user = UserContext.get()
        val now = LocalDateTime.now()

        val master = U8StockTag().apply {
            id = tagId
            this.tagNo = tagNo
            qty = totalQty
            userId = user?.userId
            realName = user?.realName ?: user?.username
            createTime = now
            deleted = false
        }

        val details = mergedQtyByStockId.map { (stockId, qty) ->
            val u8Stock = u8StockMap.getValue(stockId)
            U8StockTagDetail().apply {
                id = IdUtil.generateId()
                this.tagId = tagId
                u8StockId = stockId
                erpOrderNo = u8Stock.erpOrderNo
                inventoryCode = u8Stock.inventoryCode
                inventoryName = u8Stock.inventoryName
                this.qty = qty
                deleted = false
            }
        }

        TransactionTemplate(transactionManager).executeWithoutResult {
            plusService.save(master)
            detailPlusService.saveBatch(details)
        }

        return mapOf(
            "id" to tagId,
            "tagNo" to tagNo,
            "qty" to totalQty
        )
    }
}
