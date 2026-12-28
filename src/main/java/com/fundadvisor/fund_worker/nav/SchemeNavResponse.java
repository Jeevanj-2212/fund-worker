package com.fundadvisor.fund_worker.nav;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;


@JsonIgnoreProperties(ignoreUnknown = true)
public record SchemeNavResponse(
        SchemeMeta meta,
        List<NavPoint> data,
        String status
) {}
