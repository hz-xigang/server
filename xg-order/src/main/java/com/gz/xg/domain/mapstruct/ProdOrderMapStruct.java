package com.gz.xg.domain.mapstruct;

import com.gz.xg.domain.dto.PrepOrderDetailDto;
import com.gz.xg.domain.dto.ProdOrderDto;
import com.gz.xg.domain.entity.PrepOrderDetail;
import com.gz.xg.domain.entity.ProdOrder;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ProdOrderMapStruct {

    ProdOrderDto toDto(ProdOrder prodOrder);

    ProdOrder toEntity(ProdOrderDto dto);

    List<ProdOrderDto> toDtoList(List<ProdOrder> list);

    List<ProdOrder> toEntityList(List<ProdOrderDto> list);
}
