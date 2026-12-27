# 领券实验 · 最后一张券

先不启动服务。用 JDK 17 和本机 Maven 缓存中的 H2 2.3.232，在独立内存库里运行 [Engine 的条件更新](../engine/src/main/resources/mapper/CourseTemplateMapper.xml)。实验直接读取 XML 中的 SQL，JDBC 绑定参数。两张简化表只保留本题需要的字段和持券唯一约束。进程结束后数据消失。

## 先预测

店铺 7 的模板 101 库存为 2。按下面的顺序写下每步的数据库库存和持券总数。

1. 用户 42 首次领取，领取序号为 1。
2. 同一个用户以相同序号再次写入。扣库存执行后，插入持券记录时触发唯一约束。
3. 用户 88、99 各用一个连接，同时尝试领取最后一张。谁的更新影响行数为 0？

## 再运行

在项目根目录的 PowerShell 执行以下命令，或者用 IDEA 在 [StockLab.java](StockLab.java) 的 `stock.executeUpdate()` 和 `db.rollback()` 处阅读执行路径。

```powershell
.\practice\Run-StockLab.ps1
```

脚本只依赖本机 JDK 和 H2 缓存，不会连接实验室。若没有缓存，可以用 Maven 获取依赖。

```powershell
mvn dependency:get "-Dartifact=com.h2database:h2:2.3.232"
```

## 核对

第一步余 1 张，有 1 条持券记录。第二步写入失败，事务回滚后仍余 1 张、1 条记录。第三步赢家不固定，最终余 0 张、有 2 条记录。脚本对三个阶段分别断言，结果不符合预期会失败。

**实验边界**　第二步故意绕过 Redis，模拟相同领取序号重放。真实接口会先检查库存和限领。这里没有运行 MyBatis、Spring、Redis、消息队列或分片，也没有验证 MySQL 的具体锁行为。不要将结果当成真实接口的并发压测。

下一步打开 [同步领券方法](../engine/src/main/java/com/nageoffer/onecoupon/engine/service/impl/UserCouponServiceImpl.java#L125-L240)，找出数据库事务开始前已经改变的状态，预测它们在事务失败后会怎样。
