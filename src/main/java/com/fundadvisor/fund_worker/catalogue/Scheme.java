package com.fundadvisor.fund_worker.catalogue;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * One row of the scheme catalogue, loaded from AMFI's NAVAll.txt.
 *
 * <p>Maps to the table created by V1 and amended by V2. Hibernate runs with
 * {@code ddl-auto: validate}, so this class and the migrations must agree exactly — a mismatch
 * stops the application at startup rather than silently altering the table.
 */
@Entity
@Table(name = "schemes")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Scheme {

    /** AMFI's scheme code. The only genuinely unique key in the file — (name, plan, option) is not. */
    @Id
    @Column(name = "scheme_code")
    private Integer schemeCode;

    /** Display name: base name plus plan and option, assembled by the loader. */
    @Column(name = "scheme_name", nullable = false, columnDefinition = "TEXT")
    private String schemeName;

    /** AMFI's name as published, e.g. "Axis Children's Fund" — already free of plan/option suffixes. */
    @Column(name = "base_name", nullable = false, columnDefinition = "TEXT")
    private String baseName;

    /** Null for ~39% of AMFI rows. Null means unknown, not absent. */
    @Enumerated(EnumType.STRING)
    @Column(name = "plan", length = 16)
    private Plan plan;

    /** AMFI's original option string, kept verbatim. */
    @Column(name = "option_raw", columnDefinition = "TEXT")
    private String optionRaw;

    @Enumerated(EnumType.STRING)
    @Column(name = "option_type", length = 16)
    private OptionType optionType;

    /** From the AMC heading lines in the file, not from the data row. */
    @Column(name = "fund_house", columnDefinition = "TEXT")
    private String fundHouse;

    /** From the category heading lines. This is what makes peer comparison possible (task 3.3). */
    @Column(name = "category", columnDefinition = "TEXT")
    private String category;

    @Column(name = "isin", length = 20)
    private String isin;

    /** Refreshed nightly from the same file, after the ~11 PM IST NAV publish. */
    @Column(name = "latest_nav", precision = 14, scale = 5)
    private BigDecimal latestNav;

    @Column(name = "latest_nav_date")
    private LocalDate latestNavDate;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
