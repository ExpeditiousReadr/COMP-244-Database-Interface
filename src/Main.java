import java.sql.SQLException;
import java.sql.*;
import java.util.Properties;


public class Main {
    Connection conn = null;

    private boolean connectToDB() throws SQLException {
        //Get a properties variable so we can pass the username and
        //password to the database.
        Properties info = new Properties();
        //Type in your ID number instead of the XXXXXX
        String username = "u274697";
        String pass = "p274697";
        String schema = "schema274697_store";
        //set the username and password appropriately
        info.put( "user", username );
        info.put( "password", pass );
        //connect to the database
        conn = DriverManager.getConnection(
                "jdbc:mysql://CSDB1901/"+schema, info);
        System.out.println("connected");
        return true;
    }

    public void close() throws SQLException{
        if(conn != null){
            conn.close();
        }
    }

    private boolean insertPaymentTable(int paymentID, int client_id,
                                       int invoice_id, Date payment_date,
                                        double amount, int payment_method){
        try{
            PreparedStatement s = conn.prepareStatement("" +
                    "insert into payments values(?,?,?,?,?,?)");
            s.setInt(1, paymentID);
            s.setInt(2, client_id);
            s.setInt(3, invoice_id);
            s.setDate(4, payment_date);
            s.setDouble(5, amount);
            s.setInt(6, payment_method);
            int res = s.executeUpdate();
            if(res == 0){
                System.out.println("update failed");
                return false;
            }
            else{
                System.out.println("update succeeded");
            }

        }catch(SQLException e){
            System.out.println(e.toString());
        }
        return true;
    }

    private boolean insertIntoProducts(int product_id, String name,
                                       int quantity, double price){
        try{
            PreparedStatement s = conn.prepareStatement("" +
                    "insert into products values(?,?,?,?)");
            s.setInt(1, product_id);
            s.setString(2, name);
            s.setInt(3, quantity);
            s.setDouble(4, price);
            int res = s.executeUpdate();
            if(res == 0){
                System.out.println("update failed");
                return false;
            }
            else{
                System.out.println("update succeeded");
            }

        }catch(SQLException e){
            System.out.println(e.toString());
        }
        return true;
    }

    public void findPaymentsWithAmount(double amount) throws SQLException{
        PreparedStatement ps = conn.prepareStatement(""+
                "select * from payments where amount > ?");
        ps.setDouble(1, amount);
        ResultSet rst = ps.executeQuery();

        ResultSetMetaData rsmd = rst.getMetaData();
        for (int i = 0; i < rsmd.getColumnCount(); i++) {
            System.out.println(rsmd.getColumnName(i+1) + "\t");
        }

    }

    public void findProductsMoreExpensiveThan(String baseline) throws SQLException {
        PreparedStatement subquery = conn.prepareStatement(""+
                "select unit_price from products where name like ?");
        subquery.setString(1, "%" + baseline.toLowerCase() + "%");
        ResultSet subrst = subquery.executeQuery();
        double baseline_price = subrst.getDouble(1);
        PreparedStatement query = conn.prepareStatement(""+
                "select name, unit_price from products where unit_price > ?");
        query.setDouble(1, baseline_price);
        ResultSet queryrst = query.executeQuery();
        ResultSetMetaData queryrst_md = queryrst.getMetaData();
        for (int i = 0; i < queryrst_md.getColumnCount(); i++) {
            System.out.println(queryrst_md.getColumnName(i+1) + "\t");
        }

        while(queryrst.next()){
            System.out.printf("%s\t%f", queryrst.getString(1), queryrst.getDouble(2));
        }

    }

    public void main(String[] args) throws SQLException {
        Main db = new Main();
        if(db.connectToDB()) {
            System.out.println("success");
            /*
            String s = "select * from employees limit > (?)";
            java.sql.Date currdate = new java.sql.Date(System.currentTimeMillis());
            boolean res = db.insertPaymentTable(9,5,18,  currdate, 20.0, 1);
            boolean res2 = db.insertIntoProducts(11, "Fried Chicken", 24, 3.24);
            */

            db.findProductsMoreExpensiveThan("lettuce");
            db.close();
        }
        else
        {
            System.out.println("failed");
        }
    }
}

