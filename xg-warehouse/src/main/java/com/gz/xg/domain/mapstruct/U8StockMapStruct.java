package com.gz.xg.domain.mapstruct;

import com.gz.xg.domain.dto.U8StockDto;
import com.gz.xg.domain.entity.U8Stock;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface U8StockMapStruct {

    U8StockDto toDto(U8Stock entity);

    U8Stock toEntity(U8StockDto dto);

    List<U8StockDto> toDtoList(List<U8Stock> entities);
}
