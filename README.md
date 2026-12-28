# MOOC 在线教育平台

## 项目简介

基于 Spring Cloud 的在线教育微服务平台，涵盖课程管理、在线学习、订单交易、优惠券营销及学习互动等业务，共包含 14 个微服务。

## 技术栈

Java 11、Spring Boot、Spring Cloud Alibaba、MyBatis-Plus、MySQL、Redis、RabbitMQ、Elasticsearch、MongoDB、Nacos、Seata、XXL-JOB、Docker。

## 核心功能

- **课程学习**：课程搜索、课表管理、学习进度、笔记与考试。
- **交易营销**：购物车、订单结算、优惠券领取与优惠计算、模拟支付。
- **学习互动**：课程问答、评论点赞、笔记点赞、课程收藏与购买后评价。
- **积分体系**：签到积分、学习积分、实时及历史排行榜。

## 技术亮点

- Redis + RabbitMQ 实现优惠券异步发放及点赞统计；领券消息通过待发记录、Confirm/Return 重试及事务内消费去重保障可靠性。
- 多线程并行计算优惠券组合方案。
- Elasticsearch 实现课程搜索与检索。
- XXL-JOB 实现定时发券及统计任务。

## 项目运行

使用 JDK 11、Maven 和 Docker Desktop 搭建环境，配置 Nacos 及数据库后，通过 `start-local.ps1` 启动所需微服务。

促销服务启动时会使用幂等 SQL 创建 `coupon_receive_outbox` 表（若部署账号无 DDL 权限，先在促销数据库执行 `mooc-promotion/src/main/resources/sql/coupon-receive-outbox.sql`，再关闭 SQL 自动初始化）。未确认消息保留待发记录，按退避间隔重试；已消费记录保留用于去重。Redis 预扣与 MySQL 待发记录不在同一事务，进程在两步之间崩溃仍需对账补偿；消费失败超过原有重试策略后需处理错误队列，而非继续由生产端重发（投递确认不是消费成功）。升级前不带 requestId 的历史消息兼容原逻辑，无法保证消费去重；滚动升级前应尽量处理完旧队列。生产环境应核对共享 Nacos 配置仍启用 correlated Confirm、publisher-returns、mandatory 和 AUTO ACK，并监控待发积压、错误队列及 Redis/MySQL 对账差异。
