package com.fundadvisor.fund_worker.nav;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;


@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SchemeMeta(
        Integer schemeCode,
        String schemeName,
        String fundHouse,
        String schemeType,
        String schemeCategory,
        String isinGrowth,
        String isinDivReinvestment
) {}
