package com.fundadvisor.fund_worker;

import com.fundadvisor.fund_worker.catalogue.CatalogueLoader;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** TEMPORARY — delete after verifying task 1.2. */
@Component
@RequiredArgsConstructor
public class TempLoadRunner implements CommandLineRunner {
    private final CatalogueLoader loader;
    @Override public void run(String... args) { loader.load(); }
}
