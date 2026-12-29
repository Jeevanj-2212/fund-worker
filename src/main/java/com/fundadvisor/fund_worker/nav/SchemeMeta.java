package com.fundadvisor.fund_worker.nav;

import com.fasterxml.jackson.annotation.JsonProperty;


public record SchemeMeta(

        @JsonProperty("scheme_code")            Integer schemeCode,
        @JsonProperty("scheme_name")            String  schemeName,
        @JsonProperty("fund_house")             String  fundHouse,
        @JsonProperty("scheme_type")            String  schemeType,
        @JsonProperty("scheme_category")        String  schemeCategory,
        @JsonProperty("isin_growth")            String  isinGrowth,
        @JsonProperty("isin_div_reinvestment")  String  isinDivReinvestment   // frequently null
) {}
