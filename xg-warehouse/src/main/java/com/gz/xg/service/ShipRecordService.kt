package com.gz.xg.service

import com.baomidou.mybatisplus.core.toolkit.IdWorker
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper
import com.baomidou.mybatisplus.extension.conditions.update.UpdateChainWrapper
import com.gz.xg.base.BaseService
import com.gz.xg.domain.entity.ShipOrder
import com.gz.xg.domain.entity.ShipRecord
import com.gz.xg.domain.req.AddStockOrder
import com.gz.xg.exception.WebException
import com.gz.xg.mapper.VProTagMapper
import com.gz.xg.service.plus.ProdTagPlusService
import com.gz.xg.service.plus.ShipOrderDetailPlusService
import com.gz.xg.service.plus.ShipOrderPlusService
import com.gz.xg.service.plus.ShipRecordPlusService
import com.gz.xg.util.IdUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.DefaultTransactionDefinition
import java.math.BigDecimal

@Service
class ShipRecordService(
    private val plusService: ShipRecordPlusService,
    private  val shipOrderPlusService: ShipOrderPlusService,
    private val prodTagPlusService: ProdTagPlusService,
    private val shipOrderDetailPlusService: ShipOrderDetailPlusService,
    private val sysSequenceService: SysSequenceService,
    private val  pmt: PlatformTransactionManager,
    private val stockOutService: StockOutService
) : BaseService() {

    fun add(addStockOrder: AddStockOrder): String {

        val shipOrder = shipOrderPlusService.findByNo(addStockOrder.no)
        val tagNos = addStockOrder.tagNos.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (tagNos.isEmpty()) {
            throw WebException("纸箱条码不能为空")
        }
        val shipRecords = arrayListOf<ShipRecord>()

        val prodTags = prodTagPlusService.listByTagNos(tagNos)
        val tagByNo = prodTags.associateBy { it.tagNo }
        val missingTags = tagNos.filterNot { tagByNo.containsKey(it) }
        if (missingTags.isNotEmpty()) {
            throw WebException("条码【${missingTags.joinToString(",")}】不存在")
        }

        val orderDetails = shipOrderDetailPlusService.listByPId(shipOrder.id)
        if (orderDetails.isEmpty()) {
            throw WebException("发货单【${shipOrder.shipNo}】没有明细数据")
        }

        val historyRecords = plusService.listByShipOrder(shipOrder.shipNo)
        val historyTagNos = historyRecords.mapNotNull { it.tagNo }.filter { it.isNotBlank() }.toSet()
        val duplicateTags = tagNos.filter { historyTagNos.contains(it) }
        if (duplicateTags.isNotEmpty()) {
            throw WebException("条码【${duplicateTags.joinToString(",")}】已在此发货单中发货，请勿重复扫描")
        }

        val planQtyByInvCode = orderDetails.groupBy { it.inventoryCode }
            .mapValues { (_, details) ->
                details.fold(BigDecimal.ZERO) { acc, d -> acc.add(d.qty ?: BigDecimal.ZERO) }
            }
        val shippedQtyByInvCode = historyRecords.groupBy { it.inventoryCode }
            .mapValues { (_, records) ->
                records.fold(BigDecimal.ZERO) { acc, r -> acc.add(r.qty ?: BigDecimal.ZERO) }
            }

        val currentQtyByInvCode = linkedMapOf<String, BigDecimal>()
        for (tag in prodTags) {
            if (!planQtyByInvCode.containsKey(tag.inventoryCode)) {
                throw WebException("【${tag.tagNo}】存货编码【${tag.inventoryCode}】不在发货指令清单中")
            }
            val qty = tag.qty ?: BigDecimal.ZERO
            currentQtyByInvCode[tag.inventoryCode] =
                (currentQtyByInvCode[tag.inventoryCode] ?: BigDecimal.ZERO).add(qty)
        }

        for ((invCode, currentQty) in currentQtyByInvCode) {
            val planQty = planQtyByInvCode.getValue(invCode)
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


        val definition = DefaultTransactionDefinition()
        definition.propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRED
        val status = pmt.getTransaction(definition)

        try {

            // 1- 构建出货单
            val outNo = sysSequenceService.generateStockOut()

            prodTags.forEach { it ->
                run {
                    val record = ShipRecord()
                    record.id = IdUtil.generateId()
                    record.shipOrder = addStockOrder.no
                    val orderDetail = orderDetails.find { oIt -> oIt.inventoryCode == it.inventoryCode }
                        ?: throw WebException("【${it.tagNo}】存货编码【${it.inventoryCode}】不在发货指令清单中")

                    record.loc = orderDetail.warehouseName
                    record.inventoryCode = it.inventoryCode
                    record.inventoryName = it.inventoryName
                    record.spec = it.spec
                    record.material = orderDetail.material
                    record.unit = orderDetail.unit
                    record.weight = orderDetail.weight
                    record.qty = it.qty
                    record.unitWeight = orderDetail.unitWeight
                    record.packingMethod = orderDetail.packingMethod
                    record.specWidth = orderDetail.specWidth
                    record.customerCode = it.customerCode
                    record.tagNo = it.tagNo
                    record.shipOrder = shipOrder.shipNo

                    record.m1 = orderDetail.m1
                    record.m2 = orderDetail.m2
                    record.m3 = orderDetail.m3
                    record.m4 = orderDetail.m4
                    record.m5 = orderDetail.m5

                    shipRecords.add(record)
                }
            }
            plusService.saveBatch(shipRecords)
            val u8ErrorMsg = stockOutService.addByShip(shipRecords, outNo, shipOrder, orderDetails)

            if (allDetailsShipped) {
                LambdaUpdateChainWrapper(shipOrderPlusService.baseMapper)
                    .set(ShipOrder::getStatus, 1)
                    .eq(ShipOrder::getId, shipOrder.id)
                    .update()
            } else {
                log.info("发货单仍有未发完明细，保持 ShipOrder.status = 0: shipNo={}", shipOrder.shipNo)
            }

            pmt.commit(status)
            log.info("发货确认成功: shipNo={}, 出库单号={}, 发货条数={}", shipOrder.shipNo, outNo, shipRecords.size)
            return u8ErrorMsg
        }catch (e: Exception){
            pmt.rollback(status)
            throw WebException(e.message ?: "发货失败", e)
        }




    }

}
