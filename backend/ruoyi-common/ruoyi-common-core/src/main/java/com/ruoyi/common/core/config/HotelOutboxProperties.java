package com.ruoyi.common.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 公共 Outbox 配置。默认只装配仓储，不自动开启发布；已实现发布器的服务可显式开启。
 */
@ConfigurationProperties(prefix = "hotel.outbox")
public class HotelOutboxProperties
{
    private boolean repositoryEnabled = true;
    private boolean publisherEnabled = false;
    private String topic = "hotel-events";
    private int batchSize = 50;
    private int maxRetries = 10;

    public boolean isRepositoryEnabled()
    {
        return repositoryEnabled;
    }

    public void setRepositoryEnabled(boolean repositoryEnabled)
    {
        this.repositoryEnabled = repositoryEnabled;
    }

    public boolean isPublisherEnabled()
    {
        return publisherEnabled;
    }

    public void setPublisherEnabled(boolean publisherEnabled)
    {
        this.publisherEnabled = publisherEnabled;
    }

    public String getTopic()
    {
        return topic;
    }

    public void setTopic(String topic)
    {
        this.topic = topic;
    }

    public int getBatchSize()
    {
        return batchSize;
    }

    public void setBatchSize(int batchSize)
    {
        this.batchSize = batchSize;
    }

    public int getMaxRetries()
    {
        return maxRetries;
    }

    public void setMaxRetries(int maxRetries)
    {
        this.maxRetries = maxRetries;
    }
}
