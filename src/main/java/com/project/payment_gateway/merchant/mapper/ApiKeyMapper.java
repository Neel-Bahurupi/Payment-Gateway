package com.project.payment_gateway.merchant.mapper;

import com.project.payment_gateway.merchant.dto.response.ApiKeyResponse;
import com.project.payment_gateway.merchant.entity.ApiKey;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(componentModel = "spring")
public interface ApiKeyMapper {

    ApiKeyResponse toResponse(ApiKey apiKey);

    List<ApiKeyResponse> toResponseList(List<ApiKey> apiKeys);
}
