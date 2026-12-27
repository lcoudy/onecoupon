import java.nio.file.*;
import java.sql.*;
import java.util.regex.*;

/** Lab MySQL. Only session-private temporary tables are modified. */
class StockLab {
    static final String DB = "jdbc:mysql://127.0.0.1:13306/one_coupon_0?connectTimeout=5000&socketTimeout=8000&allowPublicKeyRetrieval=true";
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

    static String claim(Connection db, int user) throws Exception {
        try (var stock = db.prepareStatement(update);
             var insert = db.prepareStatement("INSERT INTO t_user_coupon VALUES (?, 101, 1)")) {
            db.setAutoCommit(false);
            stock.setInt(1, 1);
            stock.setInt(2, 7);
            stock.setInt(3, 101);
            stock.setInt(4, 1);
            if (stock.executeUpdate() == 0) {
                db.rollback();
                return "sold-out";
            }
            insert.setInt(1, user);
            try {
                insert.executeUpdate();
            } catch (SQLException e) {
                db.rollback();
                if (e.getErrorCode() == 1062) return "duplicate-rolled-back";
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
        try (var db = DriverManager.getConnection(DB, "onecoupon", System.getenv("COUPON_DB_PASSWORD"));
             var s = db.createStatement()) {
            try (var rs = s.executeQuery("SELECT table_schema, COUNT(*) FROM information_schema.tables " +
                    "WHERE table_schema IN ('one_coupon_0','one_coupon_1') GROUP BY table_schema")) {
                while (rs.next()) System.out.printf("%s tables=%d%n", rs.getString(1), rs.getInt(2));
            }
            if (args.length == 1 && args[0].equals("--check")) return;
            s.execute("CREATE TEMPORARY TABLE t_coupon_template(id INT PRIMARY KEY, shop_number INT, stock INT) ENGINE=InnoDB");
            s.execute("CREATE TEMPORARY TABLE t_user_coupon(user_id INT, coupon_template_id INT, receive_count INT, " +
                    "UNIQUE(user_id, coupon_template_id, receive_count)) ENGINE=InnoDB");
            s.execute("INSERT INTO t_coupon_template VALUES(101, 7, 2)");
            check(s, claim(db, 42), "issued", 1, 1);
            check(s, claim(db, 42), "duplicate-rolled-back", 1, 1);
            check(s, claim(db, 88), "issued", 0, 2);
            check(s, claim(db, 99), "sold-out", 0, 2);
        }
    }
}
