import java.nio.file.*;
import java.sql.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** Local teaching fixture. Runs only the stock SQL and a minimal insert on H2. */
class StockLab {
    static final String DB = "jdbc:h2:mem:coupon_lab;MODE=MySQL;LOCK_TIMEOUT=5000";
    static String update;

    static String readUpdate() throws Exception {
        var xml = Files.readString(Path.of("engine/src/main/resources/mapper/CourseTemplateMapper.xml"));
        var part = Pattern.compile("<update id=\"decrementCouponTemplateStock\">(.*?)</update>", Pattern.DOTALL)
                .matcher(xml);
        if (!part.find()) throw new IllegalStateException("Stock mapper not found");
        var sql = part.group(1).trim().replaceAll("\\s+", " ");
        var names = Pattern.compile("#\\{(\\w+)}").matcher(sql).results().map(m -> m.group(1)).toList();
        if (!names.equals(java.util.List.of("decrementStock", "shopNumber", "couponTemplateId", "decrementStock")))
            throw new IllegalStateException("Check mapper parameters: " + names);
        return sql.replaceAll("#\\{\\w+}", "?");
    }

    static String claim(int user, CyclicBarrier start) throws Exception {
        try (Connection db = DriverManager.getConnection(DB);
             var stock = db.prepareStatement(update);
             var insert = db.prepareStatement("INSERT INTO t_user_coupon VALUES (?, 101, 1)")) {
            db.setAutoCommit(false);
            stock.setInt(1, 1);
            stock.setInt(2, 7);
            stock.setInt(3, 101);
            stock.setInt(4, 1);
            if (start != null) start.await(5, TimeUnit.SECONDS);
            if (stock.executeUpdate() == 0) {
                db.rollback();
                return "sold-out";
            }
            insert.setInt(1, user);
            try {
                insert.executeUpdate();
            } catch (SQLException e) {
                db.rollback();
                if ("23505".equals(e.getSQLState())) return "duplicate-rolled-back";
                throw e;
            }
            db.commit();
            return "issued";
        }
    }

    static void check(Statement s, String result, String expected, int stock, int count) throws Exception {
        try (var rs = s.executeQuery("SELECT stock, (SELECT COUNT(*) FROM t_user_coupon) FROM t_coupon_template")) {
            rs.next();
            System.out.printf("%s | stock=%d | issued=%d%n", result, rs.getInt(1), rs.getInt(2));
            if (!expected.equals(result) || rs.getInt(1) != stock || rs.getInt(2) != count)
                throw new AssertionError("Unexpected result, stock or coupon count");
        }
    }

    public static void main(String[] args) throws Exception {
        update = readUpdate();
        System.out.println(update);
        try (var db = DriverManager.getConnection(DB); var s = db.createStatement()) {
            s.execute("CREATE TABLE t_coupon_template(id INT PRIMARY KEY, shop_number INT, stock INT)");
            s.execute("CREATE TABLE t_user_coupon(user_id INT, coupon_template_id INT, receive_count INT, " +
                    "UNIQUE(user_id, coupon_template_id, receive_count))");
            s.execute("INSERT INTO t_coupon_template VALUES(101, 7, 2)");
            check(s, claim(42, null), "issued", 1, 1);
            check(s, claim(42, null), "duplicate-rolled-back", 1, 1);

            var start = new CyclicBarrier(2);
            var pool = Executors.newFixedThreadPool(2);
            try {
                var a = pool.submit(() -> claim(88, start));
                var b = pool.submit(() -> claim(99, start));
                var first = a.get(12, TimeUnit.SECONDS);
                var second = b.get(12, TimeUnit.SECONDS);
                System.out.println("88=" + first + ", 99=" + second);
                check(s, first.equals("issued") ? first + "/" + second : second + "/" + first,
                        "issued/sold-out", 0, 2);
            } finally {
                pool.shutdownNow();
            }
        }
    }
}
