package com.catchu;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

/** Loads contract/demo_data.sql on every start. Exists only when catchu.demo-data is true. */
@Component
@ConditionalOnProperty("catchu.demo-data")
class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final DataSource dataSource;

    DemoDataLoader(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        var script = new ResourceDatabasePopulator(new ClassPathResource("demo_data.sql"));
        script.setSqlScriptEncoding("UTF-8");
        script.execute(dataSource);
        log.info("Demo data loaded");
    }
}
