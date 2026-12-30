package com.ruoyi.common.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.transaction.PlatformTransactionManager;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.event.HotelEventSigner;
import com.ruoyi.common.core.outbox.HotelOutboxPublisher;
import com.ruoyi.common.core.outbox.HotelOutboxRepository;
import com.ruoyi.common.core.outbox.HotelOutboxTransport;

class HotelOutboxAutoConfigurationTest
{
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
                    HotelOutboxAutoConfiguration.class))
            .withPropertyValues("spring.datasource.url=jdbc:h2:mem:outbox-auto-config;MODE=MySQL;DB_CLOSE_DELAY=-1",
                    "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa",
                    "spring.datasource.password=");

    @Test
    void repositoryIsCreatedAfterJdbcTemplateAndTransactionManagerAreAvailable()
    {
        runner.run(context ->
        {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(PlatformTransactionManager.class);
            assertThat(context).hasSingleBean(HotelOutboxRepository.class);
            assertThat(context).doesNotHaveBean(HotelOutboxPublisher.class);
        });
    }

    @Test
    void publisherIsCreatedOnlyWhenExplicitlyEnabledAndCollaboratorsExist()
    {
        runner.withPropertyValues("hotel.outbox.publisher-enabled=true", "spring.application.name=hotel-test")
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .withBean(HotelEventSigner.class, () -> mock(HotelEventSigner.class))
                .withBean(HotelOutboxTransport.class, () -> (topic, signed) -> { })
                .run(context ->
                {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(HotelOutboxRepository.class);
                    assertThat(context).hasSingleBean(HotelOutboxPublisher.class);
                });
    }

    @Test
    void absentDataSourceDoesNotCreateRepositoryOrFailTheContext()
    {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(HotelOutboxAutoConfiguration.class))
                .run(context ->
                {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(HotelOutboxRepository.class);
                    assertThat(context).doesNotHaveBean(HotelOutboxPublisher.class);
                });
    }
}
