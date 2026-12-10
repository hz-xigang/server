package com.gz.xg.domain.enums

enum class SequenceType(
    val code: Int,
    val description: String
) {
    PRODUCTION_ORDER(1, "Production Order"),
    CARTON_LABEL(2, "Carton Label"),
    PALLET(3,"Pallet"),
    STOCK_IN(4,"Stock In"),
    MOVE_STOCK(5,"Move Stock"),
    PREP_MATERIAL(6,"Perp Material"),
    STOCK_OUT(7,"Stock OUT"),
    STOCK_CHECK(8, "Stock Check"),
    U8_STOCK_TAG(9, "U8 Stock Tag"),

}
