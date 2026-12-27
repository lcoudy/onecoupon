# 第一课 · 同一个人重复领券，库存会少两张吗？

所有依赖使用实验室 Docker。笔记本上运行 IDEA、Java 和 SSH。第一次在项目根目录用 PowerShell 执行以下命令。

```powershell
.\practice\Connect-Lab.ps1
.\practice\Run-StockLab.ps1 -CheckOnly
```

第一条命令检查实验室牛券的五个容器，按需启动已停止的容器，建立或复用只监听本机地址的 SSH 端口转发。默认走 lab-pc，备用入口是参数 `-LabHost lab-pc-ts`。第二条命令用本机 JDK 17 和 MySQL Connector/J 8.3.0 查两个分片库的表数。连接配置来自本机 LabDev 的 `.run/LabDev-Engine.run.xml`，不随代码提交。看到容器启动中时等到 healthy 再执行练习。

## 先预测

店铺 7 的模板 101 库存为 2。按下面的顺序写下每步的数据库库存和持券总数。

1. 用户 42 首次领取，领取序号为 1。
2. 用户 42 以同一领取序号再次写入。库存更新成功后，持券插入触发唯一约束。
3. 用户 88 领走最后一张，随后用户 99 也来领取。哪次更新影响行数为 0？

## 运行与核对

```powershell
.\practice\Run-StockLab.ps1
```

[练习程序](StockLab.java)读取 [Engine 的条件更新](../engine/src/main/resources/mapper/CourseTemplateMapper.xml)，用 JDBC 绑定参数。仅在实验室 MySQL 的同一连接里创建两张临时 InnoDB 表，连接关闭即消失，不读写已有业务数据。依次核对库存与持券总数，预期为 (1,1)、(1,1)、(0,2)、(0,2)。第二次扣减为什么没有保留？

**边界**　练习只验证单连接下的 SQL 结果与事务回滚。它绕过了 Redis，模拟同一序号重放。真实请求可能在限领检查时就返回。它没有验证多连接竞争、Spring、分片事务或消息。完整接口实验需独立测试券与不同身份。

接着打开[同步领券方法](../engine/src/main/java/com/nageoffer/onecoupon/engine/service/impl/UserCouponServiceImpl.java#L125-L240)，找出事务开始前已经改变的状态，预测它们在事务失败后会怎样。详细安排在 [Java 学习主线](https://github.com/lcoudy/Java/blob/main/projects/onecoupon/README.md)。
