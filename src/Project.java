import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class Project {

    private Connection conn = null;
    private final List<PreparedStatement> openStatements = new ArrayList<>();

    // Constructor: connects to the database upon instantiation
    public Project() {
        try {
            if (connectToDB()) {
                System.out.println("Connected to GCC Helpers database successfully.");
            } else {
                System.out.println("Failed to connect to GCC Helpers database.");
            }
        } catch (SQLException e) {
            System.out.println("Database connection error in constructor: " + e.getMessage());
        }
    }

    private boolean connectToDB() throws SQLException {
        Properties info = new Properties();
        // replace with your credentials
        String username = "";
        String pass = "";
        String schema = "";

        info.put("user", username);
        info.put("password", pass);

        conn = DriverManager.getConnection("jdbc:mysql://CSDB1901/" + schema, info);
        return conn != null && !conn.isClosed();
    }

    private PreparedStatement prepareAndTrack(String sql) throws SQLException {
        PreparedStatement pstmt = conn.prepareStatement(sql);
        openStatements.add(pstmt);
        return pstmt;
    }

    private Time parseSqlTime(String timeStr) {
        if (timeStr == null || timeStr.trim().isEmpty()) {
            return null;
        }
        String trimmed = timeStr.trim();
        try {
            if (trimmed.length() == 5) {
                trimmed = trimmed + ":00"; // HH:mm -> HH:mm:ss
            }
            LocalTime lt = LocalTime.parse(trimmed, DateTimeFormatter.ISO_LOCAL_TIME);
            return Time.valueOf(lt);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private void printResultSetTable(ResultSet rst) throws SQLException {
        ResultSetMetaData rsmd = rst.getMetaData();
        int colCount = rsmd.getColumnCount();

        for (int i = 1; i <= colCount; i++) {
            System.out.printf("%-24s", rsmd.getColumnLabel(i));
        }
        System.out.println();
        System.out.println("-".repeat(Math.max(24, colCount * 24)));

        while (rst.next()) {
            for (int i = 1; i <= colCount; i++) {
                Object val = rst.getObject(i);
                System.out.printf("%-24s", val != null ? val.toString() : "N/A");
            }
            System.out.println();
        }
    }

    // A. List all projects: description, hosting organization(s), and first category (single SQL query)
    public void listAllProjects() {
        String sql =
                "SELECT p.projID, " +
                        "       p.description, " +
                        "       COALESCE(GROUP_CONCAT(DISTINCT o.name ORDER BY o.name SEPARATOR ', '), 'None') AS hosting_organizations, " +
                        "       COALESCE( " +
                        "           (SELECT c.name " +
                        "            FROM ProjectCat pc " +
                        "            JOIN Category c ON pc.catID = c.catID " +
                        "            WHERE pc.projID = p.projID " +
                        "            ORDER BY pc.ranking ASC, c.catID ASC " +
                        "            LIMIT 1), " +
                        "           'Uncategorized' " +
                        "       ) AS first_category " +
                        "FROM Project p " +
                        "LEFT JOIN hosts h ON p.projID = h.projID " +
                        "LEFT JOIN Organization o ON h.OrgNo = o.OrgNo " +
                        "GROUP BY p.projID, p.description " +
                        "ORDER BY p.projID";

        try {
            PreparedStatement pstmt = prepareAndTrack(sql);
            ResultSet rst = pstmt.executeQuery();

            if (!rst.isBeforeFirst()) {
                System.out.println("No projects found in the database.");
                return;
            }
            printResultSetTable(rst);
        } catch (SQLException e) {
            System.out.println("Error listing projects: " + e.getMessage());
        }
    }

    // B. Find project by date: all project attributes starting on given date (single SQL query)
    public void findProjectByDate(String date) {
        if (date == null || date.trim().isEmpty()) {
            System.out.println("Error: Date cannot be empty. Expected YYYY-MM-DD.");
            return;
        }

        String sql = "SELECT * FROM Project WHERE startingDate = ? ORDER BY projID";

        try {
            Date sqlDate = Date.valueOf(date.trim());
            PreparedStatement pstmt = prepareAndTrack(sql);
            pstmt.setDate(1, sqlDate);
            ResultSet rst = pstmt.executeQuery();

            if (!rst.isBeforeFirst()) {
                System.out.println("No projects found starting on " + sqlDate + ".");
                return;
            }
            printResultSetTable(rst);
        } catch (IllegalArgumentException e) {
            System.out.println("Error: Invalid date format '" + date + "'. Expected YYYY-MM-DD.");
        } catch (SQLException e) {
            System.out.println("Error finding project by date: " + e.getMessage());
        }
    }

    // C. Search by category: project IDs and descriptions for category (single SQL query)
    public void searchByCategory(String name) {
        if (name == null || name.trim().isEmpty()) {
            System.out.println("Error: Category name cannot be empty.");
            return;
        }

        String sql =
                "SELECT p.projID, p.description " +
                        "FROM Project p " +
                        "JOIN ProjectCat pc ON p.projID = pc.projID " +
                        "JOIN Category c ON pc.catID = c.catID " +
                        "WHERE LOWER(c.name) = LOWER(?) " +
                        "ORDER BY p.projID";

        try {
            PreparedStatement pstmt = prepareAndTrack(sql);
            pstmt.setString(1, name.trim());
            ResultSet rst = pstmt.executeQuery();

            if (!rst.isBeforeFirst()) {
                System.out.println("Error: Category '" + name.trim() + "' not found or has no projects.");
                return;
            }
            printResultSetTable(rst);
        } catch (SQLException e) {
            System.out.println("Error searching by category: " + e.getMessage());
        }
    }

    // D. Search by keywords: project IDs and descriptions matching keywords (single SQL query)
    public void searchByKeywords(String[] keywords) {
        if (keywords == null || keywords.length == 0) {
            System.out.println("Error: At least one keyword must be provided.");
            return;
        }

        List<String> validKeywords = new ArrayList<>();
        for (String kw : keywords) {
            if (kw != null && !kw.trim().isEmpty()) {
                validKeywords.add("%" + kw.trim().toLowerCase() + "%");
            }
        }

        if (validKeywords.isEmpty()) {
            System.out.println("Error: Keywords cannot be blank.");
            return;
        }

        StringBuilder sqlBuilder = new StringBuilder(
                "SELECT DISTINCT projID, description FROM Project WHERE "
        );
        for (int i = 0; i < validKeywords.size(); i++) {
            if (i > 0) {
                sqlBuilder.append(" OR ");
            }
            sqlBuilder.append("LOWER(description) LIKE ?");
        }
        sqlBuilder.append(" ORDER BY projID");

        try {
            PreparedStatement pstmt = prepareAndTrack(sqlBuilder.toString());
            for (int i = 0; i < validKeywords.size(); i++) {
                pstmt.setString(i + 1, validKeywords.get(i));
            }

            ResultSet rst = pstmt.executeQuery();
            if (!rst.isBeforeFirst()) {
                System.out.println("Error: No projects found matching the provided keywords.");
                return;
            }
            printResultSetTable(rst);
        } catch (SQLException e) {
            System.out.println("Error searching by keywords: " + e.getMessage());
        }
    }

    // E. Change the duration of a timeslot
    public boolean changeDuration(int projID, String date, String time, int newDuration) {

        String sql =
                "UPDATE TimeSlot SET duration = ? " +
                        "WHERE projID = ? AND Day like ? AND startingTime like ?";

        try {
            PreparedStatement pstmt = prepareAndTrack(sql);
            pstmt.setInt(1, newDuration);
            pstmt.setInt(2, projID);
            pstmt.setString(3, date);
            pstmt.setString(4, time);

            int rows = pstmt.executeUpdate();
            if (rows > 0) {
                System.out.println("Timeslot duration updated successfully for project " + projID + ".");
                return true;
            } else {
                System.out.println("Error: Timeslot not found for project " + projID +
                        " on " + date + " at " + time + ".");
                return false;
            }
        } catch (SQLException e) {
            System.out.println("Error changing timeslot duration: " + e.getMessage());
            return false;
        }
    }

    // F. Volunteer for a timeslot
    // Note: this function does not update nVolNeeded in the projects table, as it assumes a working trigger
    public boolean volunteer(int projID, String date, String time, int VolID) {

        try {
            // 1. Verify volunteer exists
            PreparedStatement volStmt = prepareAndTrack(
                    "SELECT VolID FROM Volunteer WHERE VolID = ?"
            );
            volStmt.setInt(1, VolID);
            ResultSet volRs = volStmt.executeQuery();
            if (!volRs.next()) {
                System.out.println("Error: Volunteer ID " + VolID + " not found. Sign up incomplete.");
                return false;
            }


            // 2. Verify timeslot and project status
            PreparedStatement slotStmt = prepareAndTrack(
                    "SELECT p.status, ts.nVolneeded, " +
                            "       (SELECT COUNT(*) FROM ProjVolunteers pv " +
                            "        WHERE pv.projID = ts.projID AND pv.Day = ts.Day AND pv.startingTime = ts.startingTime) AS registered_count " +
                            "FROM Project p " +
                            "JOIN TimeSlot ts ON p.projID = ts.projID " +
                            "WHERE ts.projID = ? AND ts.Day = ? AND ts.startingTime = ?"
            );
            slotStmt.setInt(1, projID);
            slotStmt.setString(2, date);
            slotStmt.setString(3, time);

            ResultSet slotRs = slotStmt.executeQuery();
            if (!slotRs.next()) {
                System.out.println("Error: Timeslot not found for project " + projID +
                        " on " + date + " at " + time + ". Sign up incomplete.");
                return false;
            }

            String status = slotRs.getString("status");
            if (status == null || !"open".equalsIgnoreCase(status.trim())) {
                System.out.println("Sign up incomplete: Project " + projID +
                        " is not open (current status: " + status + ").");
                return false;
            }

            int needed = slotRs.getInt("nVolneeded");
            int registered = slotRs.getInt("registered_count");
            if (registered >= needed) {
                System.out.println("This timeslot is fulfilled (" + registered + "/" +
                        needed + " volunteers). Sign up incomplete.");
                return false;
            }

            // 3. Insert volunteer signup
            PreparedStatement insertStmt = prepareAndTrack(
                    "INSERT INTO ProjVolunteers (VolID, projID, Day, startingTime) VALUES (?, ?, ?, ?)"
            );
            insertStmt.setInt(1, VolID);
            insertStmt.setInt(2, projID);
            insertStmt.setString(3, date);
            insertStmt.setString(4, time);

            int rows = insertStmt.executeUpdate();
            if (rows > 0) {
                System.out.println("Sign up complete: Volunteer " + VolID +
                        " registered for project " + projID + " on " + date + " at " + time + ".");
                return true;
            } else {
                System.out.println("Sign up incomplete: Could not record volunteer registration.");
                return false;
            }
        } catch (SQLException e) {
            System.out.println("Sign up incomplete due to database error: " + e.getMessage());
            return false;
        }
    }

    // G. Add a project using known YYYY-MM-DD format and SQL CURDATE()
    public boolean addProject(int orgNo, String description, String startingDate,
                           String endDate, String location, int nVolunteers) {
        if (startingDate == null || endDate == null ||
                startingDate.trim().isEmpty() || endDate.trim().isEmpty()) {
            System.out.println("Error: startingDate and endDate are required (YYYY-MM-DD).");
            return false;
        }
        if (nVolunteers <= 0) {
            System.out.println("Error: Number of volunteers needed must be greater than 0.");
            return false;
        }

        Date start;
        Date end;
        try {
            start = Date.valueOf(startingDate.trim());
            end = Date.valueOf(endDate.trim());
        } catch (IllegalArgumentException e) {
            System.out.println("Error: Invalid date format. Expected YYYY-MM-DD.");
            return false;
        }

        if (end.before(start)) {
            System.out.println("Error: endDate (" + end + ") cannot be earlier than startingDate (" + start + ").");
            return false;
        }

        boolean previousAutoCommit = true;
        try {
            // Check startingDate >= CURDATE() on the database server
            PreparedStatement dateCheckStmt = prepareAndTrack(
                    "SELECT (? < CURDATE()) AS before_today"
            );
            dateCheckStmt.setDate(1, start);
            ResultSet dateRs = dateCheckStmt.executeQuery();
            if (dateRs.next() && dateRs.getBoolean("before_today")) {
                System.out.println("Error: startingDate (" + start + ") cannot be earlier than today's date.");
                return false;
            }

            if (!organizationExists(orgNo)) {
                System.out.println("Error: Organization number " + orgNo + " does not exist.");
                return false;
            }

            previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            int nextProjID = getNextProjectId();
            insertProjectRow(nextProjID, description, start, end, location, nVolunteers);
            insertHostRow(orgNo, nextProjID);

            conn.commit();
            System.out.println("Project added successfully with projID = " + nextProjID +
                    " and hosted by organization " + orgNo + ".");

        } catch (SQLException e) {
            try {
                if (conn != null) {
                    conn.rollback();
                }
            } catch (SQLException rollbackEx) {
                System.out.println("Rollback error: " + rollbackEx.getMessage());
            }
            System.out.println("Error adding project: " + e.getMessage());
        } finally {
            try {
                if (conn != null) {
                    conn.setAutoCommit(previousAutoCommit);
                }
            } catch (SQLException autoCommitEx) {
                System.out.println("Error restoring auto-commit: " + autoCommitEx.getMessage());
            }
        }
        return true;
    }

    private boolean organizationExists(int orgNo) throws SQLException {
        PreparedStatement pstmt = prepareAndTrack("SELECT OrgNo FROM Organization WHERE OrgNo = ?");
        pstmt.setInt(1, orgNo);
        ResultSet rst = pstmt.executeQuery();
        return rst.next();
    }

    private int getNextProjectId() throws SQLException {
        PreparedStatement pstmt = prepareAndTrack(
                "SELECT COALESCE(MAX(projID), 0) + 1 AS next_id FROM Project"
        );
        ResultSet rst = pstmt.executeQuery();
        if (rst.next()) {
            return rst.getInt("next_id");
        }
        return 1;
    }

    private void insertProjectRow(int projID, String description, Date start,
                                  Date end, String location, int nVolunteers) throws SQLException {
        PreparedStatement pstmt = prepareAndTrack(
                "INSERT INTO Project (projID, description, startingDate, endDate, location, nVolNeeded, status) " +
                        "VALUES (?, ?, ?, ?, ?, ?, 'open')"
        );
        pstmt.setInt(1, projID);
        pstmt.setString(2, description);
        pstmt.setDate(3, start);
        pstmt.setDate(4, end);
        pstmt.setString(5, location);
        pstmt.setInt(6, nVolunteers);
        pstmt.executeUpdate();
    }

    private void insertHostRow(int orgNo, int projID) throws SQLException {
        PreparedStatement pstmt = prepareAndTrack(
                "INSERT INTO hosts (OrgNo, projID) VALUES (?, ?)"
        );
        pstmt.setInt(1, orgNo);
        pstmt.setInt(2, projID);
        pstmt.executeUpdate();
    }

    // H. Cleanly close prepared statements and database connection
    public void exitApplication() {
        for (PreparedStatement stmt : openStatements) {
            if (stmt != null) {
                try {
                    if (!stmt.isClosed()) {
                        stmt.close();
                    }
                } catch (SQLException e) {
                    System.out.println("Error closing PreparedStatement: " + e.getMessage());
                }
            }
        }
        openStatements.clear();

        if (conn != null) {
            try {
                if (!conn.isClosed()) {
                    conn.close();
                }
                System.out.println("Database connection closed. Exiting application cleanly.");
            } catch (SQLException e) {
                System.out.println("Error closing database connection: " + e.getMessage());
            }
        }
    }

    // Main method: exercises every required method with meaningful sample data
    public static void main(String[] args) {
        Project app = new Project();


        System.out.println("\n--- A. List All Projects ---");
        app.listAllProjects();

        System.out.println("\n--- B. Find Project by Date ---");
        app.findProjectByDate("2022-02-09"); // should return "girls who code at gcc"
        app.findProjectByDate("invalid-date"); // should raise an error

        System.out.println("\n--- C. Search by Category ---");
        app.searchByCategory("educational"); // should return "girls who code at gcc"
        app.searchByCategory("NonExistentCategory"); // should raise an error

        System.out.println("\n--- D. Search by Keywords ---");
        app.searchByKeywords(new String[]{"birthday", "cleanup"}); // should return "beverly's birthdays"
        app.searchByKeywords(new String[]{"correcthorsebatterystaple"}); // should raise an error

        System.out.println("\n--- E. Change Timeslot Duration ---");
        // should 2211 == projID for "Girls who Code"
        app.changeDuration(2211, "2022-02-09", "10:00:00", 180);

        System.out.println("\n--- F. Volunteer for a Timeslot ---");
        // this makes charles smith (volID 9189) sign up for beverly's birthdays
        // This doesn't increment nVolNeeded (it assumes a working trigger in the db)
        app.volunteer(2212, "2021-10-24", "10:00:00", 9189);

        System.out.println("\n--- G. Add a Project ---");
        String futureStart = "2027-06-28";
        String futureEnd = "2027-06-28";
        String pastStart = Date.valueOf(LocalDate.now().minusDays(1)).toString();
        boolean success = app.addProject(10002, "Elon Musk's Birthday Party", futureStart, futureEnd, "Mars", 1000000);
        boolean success2 = app.addProject(1, "Invalid date project", pastStart, futureEnd, "Hall", 5);

        System.out.println("\n--- H. Exit Application ---");
        app.exitApplication();
    }
}