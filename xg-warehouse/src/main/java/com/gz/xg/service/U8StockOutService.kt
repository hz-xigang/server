package com.gz.xg.service

import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper
import com.google.gson.Gson
import com.gz.xg.UserContext
import com.gz.xg.base.BaseService
import com.gz.xg.domain.entity.ShipOrder
import com.gz.xg.domain.entity.ShipRecord
import com.gz.xg.domain.entity.U8StockOut
import com.gz.xg.domain.entity.U8StockOutDetail
import com.gz.xg.domain.req.ShipU8StockOutReq
import com.gz.xg.exception.WebException
import com.gz.xg.service.plus.ShipOrderDetailPlusService
import com.gz.xg.service.plus.ShipOrderPlusService
import com.gz.xg.service.plus.ShipRecordPlusService
import com.gz.xg.service.plus.U8StockOutDetailPlusService
import com.gz.xg.service.plus.U8StockOutPlusService
import com.gz.xg.service.plus.U8StockPlusService
import com.gz.xg.service.plus.U8StockTagDetailPlusService
import com.gz.xg.service.plus.U8StockTagPlusService
import com.gz.xg.u8.dto.U8StockMoveDetailRequest
import com.gz.xg.u8.dto.U8StockMoveRequest
import com.gz.xg.u8.service.U8SqlService
import com.gz.xg.u8.service.U8StockMoveService
import com.gz.xg.util.IdUtil
import com.gz.xg.util.LocUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * U8 旧库存发货出库业务服务。
 */
@Service
class U8StockOutService(
    private val plusService: U8StockOutPlusService,
    private val detailPlusService: U8StockOutDetailPlusService,
    private val u8StockTagPlusService: U8StockTagPlusService,
    private val u8StockTagDetailPlusService: U8StockTagDetailPlusService,
    private val u8StockPlusService: U8StockPlusService,
    private val shipOrderPlusService: ShipOrderPlusService,
    private val shipOrderDetailPlusService: ShipOrderDetailPlusService,
    private val shipRecordPlusService: ShipRecordPlusService,
    private val sysSequenceService: SysSequenceService,
    private val u8StockMoveService: U8StockMoveService,
    private val u8SqlService: U8SqlService,
    private val transactionManager: PlatformTransactionManager
) : BaseService() {

    private data class ValidatedShipOutContext(
        val shipOrder: ShipOrder,
        val orderDetailMap: Map<String, com.gz.xg.domain.entity.ShipOrderDetail>,
        val tags: List<com.gz.xg.domain.entity.U8StockTag>,
        val tagById: Map<String, com.gz.xg.domain.entity.U8StockTag>,
        val tagDetails: List<com.gz.xg.domain.entity.U8StockTagDetail>,
        val u8StockMap: Map<String, com.gz.xg.domain.entity.U8Stock>,
        val deductQtyByStockId: Map<String, BigDecimal>,
        val allDetailsShipped: Boolean
    )

    /**
     * 扫码校验单个 U8 打标流水号并返回可展示的明细列表。
     */
    fun checkTagByShip(tagNo: String, shipNo: String): List<Map<String, Any?>> {
        val cleanTagNo = tagNo.trim()
        if (cleanTagNo.isBlank()) {
            throw WebException("U8打标流水号不能为空")
        }
        val cleanShipNo = shipNo.trim()
        if (cleanShipNo.isBlank()) {
            throw WebException("发货单号不能为空")
        }

        val ctx = validateShipAndTags(cleanShipNo, listOf(cleanTagNo))
        val tag = ctx.tags.first()
        return ctx.tagDetails.map { detail ->
            val u8Stock = ctx.u8StockMap.getValue(detail.u8StockId)
            linkedMapOf<String, Any?>(
                "id" to detail.id,
                "tagNo" to tag.tagNo,
                "prodOrderId" to detail.inventoryCode,
                "inventoryCode" to detail.inventoryCode,
                "inventoryName" to detail.inventoryName,
                "erpOrderNo" to detail.erpOrderNo,
                "spec" to (detail.inventoryName ?: u8Stock.inventoryName),
                "locId" to u8Stock.locId,
                "locCode" to u8Stock.locCode,
                "qty" to detail.qty,
                "realName" to tag.realName,
                "createTime" to tag.createTime
            )
        }
    }

    /**
     * 旧库存发货出库：
     * 1. 校验发货单与 U8 打标流水号集合及明细；
     * 2. 推送 U8 成品出仓单（失败则整体回滚）；
     * 3. 写入 U8StockOut / U8StockOutDetail 与 ShipRecord，并更新 ShipOrder.status = 1；
     * 4. 软删除 U8StockTag 与 U8StockTagDetail；
     * 5. 扣减 U8Stock.qty（若 <= 0 则同步软删除 U8Stock）。
     */
    fun addByShip(req: ShipU8StockOutReq): Map<String, Any> {
        val shipNo = req.shipNo.trim()
        if (shipNo.isBlank()) {
            throw WebException("发货单号不能为空")
        }
        val tagNos = req.tagNos.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (tagNos.isEmpty()) {
            throw WebException("U8打标流水号集合不能为空")
        }

        val ctx = validateShipAndTags(shipNo, tagNos)
        val shipOrder = ctx.shipOrder
        val orderDetailMap = ctx.orderDetailMap
        val tags = ctx.tags
        val tagById = ctx.tagById
        val tagDetails = ctx.tagDetails
        val u8StockMap = ctx.u8StockMap
        val deductQtyByStockId = ctx.deductQtyByStockId

        val outId = IdUtil.generateId()
        val outNo = sysSequenceService.generateStockOut()
        val user = UserContext.get()
        val now = LocalDateTime.now()
        val totalQty = tagDetails.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.qty ?: BigDecimal.ZERO) }

        val outDetails = tagDetails.map { detail ->
            val tag = tagById.getValue(detail.tagId)
            val u8Stock = u8StockMap.getValue(detail.u8StockId)
            U8StockOutDetail().apply {
                id = IdUtil.generateId()
                this.outId = outId
                tagId = tag.id
                tagNo = tag.tagNo
                u8StockId = detail.u8StockId
                erpOrderNo = detail.erpOrderNo
                inventoryCode = detail.inventoryCode
                inventoryName = detail.inventoryName
                locCode = u8Stock.locCode
                locId = u8Stock.locId
                qty = detail.qty
                deleted = false
            }
        }

        val shipRecords = tagDetails.map { detail ->
            val tag = tagById.getValue(detail.tagId)
            val orderDetail = orderDetailMap.getValue(detail.inventoryCode)
            ShipRecord().apply {
                id = IdUtil.generateId()
                this.shipOrder = shipOrder.shipNo
                loc = orderDetail.warehouseName
                inventoryCode = detail.inventoryCode
                inventoryName = detail.inventoryName
                spec = orderDetail.spec
                material = orderDetail.material
                unit = orderDetail.unit
                weight = orderDetail.weight
                qty = detail.qty
                unitWeight = orderDetail.unitWeight
                packingMethod = orderDetail.packingMethod
                specWidth = orderDetail.specWidth
                customerCode = shipOrder.customerCode
                tagNo = tag.tagNo
                m1 = orderDetail.m1
                m2 = orderDetail.m2
                m3 = orderDetail.m3
                m4 = orderDetail.m4
                m5 = orderDetail.m5
            }
        }

        val clearedStockIds = deductQtyByStockId.filter { (stockId, deductQty) ->
            val currentQty = u8StockMap.getValue(stockId).qty ?: BigDecimal.ZERO
            currentQty.subtract(deductQty) <= BigDecimal.ZERO
        }.keys

        val todayStr = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        val u8DetailList = outDetails.filter { it.u8StockId in clearedStockIds }
            .groupBy { it.inventoryCode to (it.erpOrderNo?.trim() ?: "") }
            .values
            .mapIndexed { index, group ->
                val first = group.first()
                val orderDetail = orderDetailMap.getValue(first.inventoryCode)
                val resolvedInvCode = orderDetail.inventoryCode ?: first.inventoryCode
                val batchNo = first.erpOrderNo?.trim().orEmpty()
                val u8PositionOut = if (!resolvedInvCode.isNullOrBlank() && batchNo.isNotBlank()) {
                    u8SqlService.getBatchProperty(resolvedInvCode, batchNo)
                } else {
                    null
                }
                val resolvedPositionOut = if (!u8PositionOut.isNullOrBlank()) {
                    u8PositionOut
                } else {
                    val fallback = LocUtil.joinLocCodesById(group.map { it.locId to it.locCode })
                    log.warn(
                        "GetBatchProperty 未获取到 U8 原货位，回退本地库位拼接: inventoryCode={}, erpOrderNo={}, fallback={}",
                        resolvedInvCode,
                        batchNo,
                        fallback
                    )
                    fallback
                }

                U8StockMoveDetailRequest().apply {
                    rowNo = index + 1
                    inventoryCode = resolvedInvCode
                    invPositionOut = resolvedPositionOut
                    invPositionIn = ""
                    packingMethod = orderDetail.packingMethod
                    specWidth = orderDetail.specWidth?.takeIf { it.isNotBlank() } ?: "0"
                    this.batchNo = batchNo
                    rowMemo = "U8旧库存出库 共 ${group.size} 条"
                }
            }

        val needSyncU8 = u8DetailList.isNotEmpty()
        val stockOut = U8StockOut().apply {
            id = outId
            receiptNo = outNo
            shipOrderNo = shipOrder.shipNo
            qty = totalQty
            userId = user?.userId
            realName = user?.realName ?: user?.username
            u8Sync = if (needSyncU8) 1 else 2
            createTime = now
            deleted = false
        }

        val u8Request = U8StockMoveRequest().apply {
            orderCode = outNo
            orderDate = todayStr
            warehouseCode = "01"
            handler = "曾伟生"
            verifyDate = todayStr
            maker = user?.realName ?: user?.username ?: ""
            memo = shipOrder.m3 ?: "U8旧库存发货出库"
            details = u8DetailList
        }

        TransactionTemplate(transactionManager).executeWithoutResult {
            if (needSyncU8) {
                val response = try {
                    u8StockMoveService.pushStockMove(u8Request)
                } catch (e: Exception) {
                    log.error("U8 旧库存发货货位调整接口调用异常: receiptNo={}, shipNo={}", outNo, shipOrder.shipNo, e)
                    throw WebException("U8发货货位调整接口调用异常: ${e.message}")
                }
                if (!response.isSuccess) {
                    log.error(
                        "U8 旧库存发货货位调整推送失败: receiptNo={}, shipNo={}, 原因={}",
                        outNo,
                        shipOrder.shipNo,
                        response.returnMessage
                    )
                    throw WebException("U8发货货位调整推送失败: ${response.returnMessage ?: "未知错误"}")
                }
            } else {
                log.info("U8 旧库存本次出库未清零任何 U8Stock，跳过 U8 货位调整推送: receiptNo={}, shipNo={}", outNo, shipOrder.shipNo)
            }

            System.err.println(Gson().toJson(u8Request))

            plusService.save(stockOut)
            detailPlusService.saveBatch(outDetails)
            shipRecordPlusService.saveBatch(shipRecords)

            tags.forEach { it.deleted = true }
            u8StockTagPlusService.updateBatchById(tags)

            tagDetails.forEach { it.deleted = true }
            u8StockTagDetailPlusService.updateBatchById(tagDetails)

            val updatedStocks = deductQtyByStockId.map { (stockId, deductQty) ->
                val u8Stock = u8StockMap.getValue(stockId)
                val remaining = (u8Stock.qty ?: BigDecimal.ZERO).subtract(deductQty)
                if (remaining <= BigDecimal.ZERO) {
                    u8Stock.qty = BigDecimal.ZERO
                    u8Stock.deleted = true
                } else {
                    u8Stock.qty = remaining
                }
                u8Stock
            }
            u8StockPlusService.updateBatchById(updatedStocks)

            if (ctx.allDetailsShipped) {
                LambdaUpdateChainWrapper(shipOrderPlusService.baseMapper)
                    .set(ShipOrder::getStatus, 1)
                    .eq(ShipOrder::getId, shipOrder.id)
                    .update()
            } else {
                log.info("发货单仍有未发完明细，保持 ShipOrder.status = 0: shipNo={}", shipOrder.shipNo)
            }
        }

        log.info(
            "U8 旧库存发货出库完成: shipNo={}, receiptNo={}, tagCount={}, totalQty={}",
            shipOrder.shipNo,
            outNo,
            tags.size,
            totalQty
        )

        return mapOf(
            "id" to outId,
            "receiptNo" to outNo,
            "shipOrderNo" to shipOrder.shipNo,
            "qty" to totalQty,
            "u8Synced" to needSyncU8,
            "shipOrderCompleted" to ctx.allDetailsShipped
        )
    }

    private fun validateShipAndTags(
        shipNo: String,
        tagNos: List<String>
    ): ValidatedShipOutContext {
        val shipOrder = shipOrderPlusService.findByNo(shipNo)
        val orderDetails = shipOrderDetailPlusService.listByPId(shipOrder.id)
        if (orderDetails.isEmpty()) {
            throw WebException("发货单【${shipOrder.shipNo}】没有明细数据")
        }
        val orderDetailMap = orderDetails.associateBy { it.inventoryCode }

        val tags = u8StockTagPlusService.listActiveByTagNos(tagNos)
        val tagByNo = tags.associateBy { it.tagNo }
        val missingTagNos = tagNos.filterNot { tagByNo.containsKey(it) }
        if (missingTagNos.isNotEmpty()) {
            throw WebException("【${missingTagNos.joinToString(",")}】U8打标流水号不存在或已出库")
        }

        val tagIds = tags.map { it.id }
        val tagById = tags.associateBy { it.id }
        val tagDetails = u8StockTagDetailPlusService.listActiveByTagIds(tagIds)
        if (tagDetails.isEmpty()) {
            throw WebException("所选U8打标流水号没有有效明细")
        }
        val detailTagIds = tagDetails.map { it.tagId }.toSet()
        val emptyTags = tags.filterNot { detailTagIds.contains(it.id) }
        if (emptyTags.isNotEmpty()) {
            throw WebException("【${emptyTags.joinToString(",") { it.tagNo }}】U8打标流水号没有有效明细")
        }

        val stockIds = tagDetails.map { it.u8StockId }.distinct()
        val u8StockMap = u8StockPlusService.listByIds(stockIds)
            .filter { it.deleted == null || it.deleted == false }
            .associateBy { it.id }

        val deductQtyByStockId = linkedMapOf<String, BigDecimal>()
        val currentQtyByInvCode = linkedMapOf<String, BigDecimal>()
        for (detail in tagDetails) {
            val tag = tagById.getValue(detail.tagId)
            if (!orderDetailMap.containsKey(detail.inventoryCode)) {
                throw WebException("【${tag.tagNo}】存货编码【${detail.inventoryCode}】不在发货指令清单中")
            }
            if (!u8StockMap.containsKey(detail.u8StockId)) {
                throw WebException("【${tag.tagNo}】关联的旧库存记录【${detail.u8StockId}】不存在或已删除")
            }
            val qty = detail.qty ?: BigDecimal.ZERO
            if (qty <= BigDecimal.ZERO) {
                throw WebException("【${tag.tagNo}】存在数量小于等于0的打标明细")
            }
            deductQtyByStockId[detail.u8StockId] =
                (deductQtyByStockId[detail.u8StockId] ?: BigDecimal.ZERO).add(qty)
            currentQtyByInvCode[detail.inventoryCode] =
                (currentQtyByInvCode[detail.inventoryCode] ?: BigDecimal.ZERO).add(qty)
        }

        for ((stockId, deductQty) in deductQtyByStockId) {
            val u8Stock = u8StockMap.getValue(stockId)
            val currentQty = u8Stock.qty ?: BigDecimal.ZERO
            if (currentQty < deductQty) {
                throw WebException(
                    "旧库存【${u8Stock.inventoryCode} / ${u8Stock.locCode}】剩余数量(${currentQty})不足以扣减(${deductQty})"
                )
            }
        }

        val planQtyByInvCode = orderDetails.groupBy { it.inventoryCode }
            .mapValues { (_, details) ->
                details.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.qty ?: BigDecimal.ZERO) }
            }
        val shippedQtyByInvCode = shipRecordPlusService.listByShipOrder(shipOrder.shipNo)
            .groupBy { it.inventoryCode }
            .mapValues { (_, records) ->
                records.fold(BigDecimal.ZERO) { acc, item -> acc.add(item.qty ?: BigDecimal.ZERO) }
            }

        for ((invCode, currentQty) in currentQtyByInvCode) {
            val planQty = planQtyByInvCode[invCode] ?: BigDecimal.ZERO
            val alreadyShipped = shippedQtyByInvCode[invCode] ?: BigDecimal.ZERO
            val newTotal = alreadyShipped.add(currentQty)
            if (newTotal > planQty) {
                throw WebException(
                    "存货编码【${invCode}】累计发货数量(${newTotal})不能大于发货单明细计划数量(${planQty})"
                )
            }
        }

        val allDetailsShipped = planQtyByInvCode.all { (invCode, planQty) ->
            val alreadyShipped = shippedQtyByInvCode[invCode] ?: BigDecimal.ZERO
            val currentQty = currentQtyByInvCode[invCode] ?: BigDecimal.ZERO
            alreadyShipped.add(currentQty) >= planQty
        }

        return ValidatedShipOutContext(
            shipOrder = shipOrder,
            orderDetailMap = orderDetailMap,
            tags = tags,
            tagById = tagById,
            tagDetails = tagDetails,
            u8StockMap = u8StockMap,
            deductQtyByStockId = deductQtyByStockId,
            allDetailsShipped = allDetailsShipped
        )
    }
}
