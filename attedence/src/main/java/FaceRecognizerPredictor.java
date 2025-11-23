// FaceRecognizerPredictor.java
import com.sun.speech.freetts.Voice;
import com.sun.speech.freetts.VoiceManager;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.javacpp.IntPointer;
import org.bytedeco.javacv.CanvasFrame;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;

import javax.swing.*;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static org.bytedeco.opencv.global.opencv_imgcodecs.imwrite;
import static org.bytedeco.opencv.global.opencv_imgproc.*;

public class FaceRecognizerPredictor {

    // ---------- Config ----------
    private static final String JDBC_URL = "jdbc:mysql://localhost:3306/attendance_db";
    private static final String JDBC_USER = "root";
    private static final String JDBC_PASS = "Harsh@123";

    private static final String CASCADE_PATH = "src/main/resources/haarcascade_frontalface_alt.xml";
    private static final String MODEL_ROOT_PATH = System.getProperty("user.dir") + File.separator + "trainedModel.yml";
    private static final String MODEL_RESOURCE_PATH = "src/main/resources/trainedModel.yml";

    private static final String CAPTURE_DIR = "captured";

    // label -> "Name (roll)"
    private static final Map<Integer, String> labelToNameMap = new HashMap<>();
    static {
        labelToNameMap.put(0, "Harsh Tiwari (32)");
        labelToNameMap.put(1, "Kunal Bhurse (38)");
        labelToNameMap.put(2, "Om Vaidya (44)");
        labelToNameMap.put(3, "Raj Upadhyay (52)");
    }

    public static void main(String[] args) throws Exception {
        // Make capture dir
        new File(CAPTURE_DIR).mkdirs();

        // Ensure tables exist
        ensureAttendanceLogsTableExists();
        ensureDailySummaryTableExists();

        // Load Haar cascade
        CascadeClassifier faceDetector = new CascadeClassifier(CASCADE_PATH);
        if (faceDetector.empty()) {
            System.err.println("❌ Failed to load Haar Cascade at: " + CASCADE_PATH);
            return;
        }

        // Load LBPH recognizer
        LBPHFaceRecognizer recognizer = LBPHFaceRecognizer.create();
        String modelPathToUse = null;
        if (Files.exists(Path.of(MODEL_ROOT_PATH))) modelPathToUse = MODEL_ROOT_PATH;
        else if (Files.exists(Path.of(MODEL_RESOURCE_PATH))) modelPathToUse = MODEL_RESOURCE_PATH;

        if (modelPathToUse == null) {
            System.err.println("❌ trainedModel.yml not found.");
            return;
        }
        try {
            recognizer.read(modelPathToUse);
        } catch (Exception e) {
            System.err.println("❌ Failed to read model at: " + modelPathToUse);
            e.printStackTrace();
            return;
        }

        // Start camera
        OpenCVFrameGrabber grabber = new OpenCVFrameGrabber(0);
        try {
            grabber.start();
        } catch (org.bytedeco.javacv.FrameGrabber.Exception e) {
            System.err.println("❌ Cannot start camera:");
            e.printStackTrace();
            return;
        }

        OpenCVFrameConverter.ToMat converter = new OpenCVFrameConverter.ToMat();
        CanvasFrame canvas = new CanvasFrame("Face Recognition Attendance");
        canvas.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        System.out.println("Camera started. Waiting for faces...");

        boolean punchRecorded = false;

        while (canvas.isVisible() && !punchRecorded) {
            Frame frame = null;
            try {
                frame = grabber.grab();
            } catch (org.bytedeco.javacv.FrameGrabber.Exception e) {
                e.printStackTrace();
            }
            if (frame == null) continue;

            Mat image = converter.convert(frame);
            if (image == null) continue;

            Mat gray = new Mat();
            cvtColor(image, gray, COLOR_BGR2GRAY);

            RectVector faces = new RectVector();
            faceDetector.detectMultiScale(gray, faces);

            for (int i = 0; i < faces.size(); i++) {
                Rect faceRect = faces.get(i);
                rectangle(image, faceRect, new Scalar(0, 255, 0, 0));

                Mat faceROI = new Mat(gray, faceRect);
                resize(faceROI, faceROI, new Size(160, 160));

                IntPointer labelPtr = new IntPointer(1);
                DoublePointer confPtr = new DoublePointer(1);
                recognizer.predict(faceROI, labelPtr, confPtr);

                int predictedLabel = labelPtr.get(0);
                double conf = confPtr.get(0);

                System.out.printf("Predicted: %d | Confidence: %.2f%n", predictedLabel, conf);

                if (labelToNameMap.containsKey(predictedLabel) && conf < 80) {
                    // recognized face

                    String nameWithRoll = labelToNameMap.get(predictedLabel);
                    String savedPath = saveCapturedFace(image, nameWithRoll);

                    // record punch and update summary
                    boolean success = recordPunchAndUpdateSummary(nameWithRoll, savedPath);
                    if (success) {
                        punchRecorded = true;
                        break; // stop after one punch
                    }
                } else {
                    putText(image, "Unknown", new Point(faceRect.x(), faceRect.y() - 10),
                            FONT_HERSHEY_SIMPLEX, 1.0, new Scalar(0, 0, 255, 0), 2, LINE_AA, false);
                }
            }

            canvas.showImage(converter.convert(image));
        }

        try {
            grabber.stop();
        } catch (Exception e) {
            // ignore
        }
        canvas.dispose();

        System.out.println("Attendance punch recorded. Camera closed.");
    }

    private static String saveCapturedFace(Mat image, String labelText) {
        String ts = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now());
        String filename = CAPTURE_DIR + File.separator + labelText.replaceAll("[^a-zA-Z0-9]", "_") + "_" + ts + ".jpg";
        imwrite(filename, image);
        System.out.println("Saved image: " + filename);
        return filename;
    }

    private static void ensureAttendanceLogsTableExists() {
        String create = "CREATE TABLE IF NOT EXISTS attendance_logs (" +
                "id INT AUTO_INCREMENT PRIMARY KEY, " +
                "name VARCHAR(100) NOT NULL, " +
                "roll_number INT NOT NULL, " +
                "punch_time DATETIME NOT NULL, " +
                "punch_type ENUM('IN','OUT') NOT NULL, " +
                "image_path VARCHAR(255), " +
                "INDEX idx_roll_time (roll_number, punch_time) " +
                ") ENGINE=InnoDB";
        try (Connection conn = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASS);
             PreparedStatement ps = conn.prepareStatement(create)) {
            ps.execute();
            System.out.println("Ensured attendance_logs table exists.");
        } catch (SQLException e) {
            System.err.println("❌ Could not create attendance_logs table:");
            e.printStackTrace();
        }
    }

    private static void ensureDailySummaryTableExists() {
        String create = "CREATE TABLE IF NOT EXISTS daily_attendance_summary (" +
                "id INT AUTO_INCREMENT PRIMARY KEY, " +
                "name VARCHAR(100) NOT NULL, " +
                "roll_number INT NOT NULL, " +
                "date DATE NOT NULL, " +
                "first_in TIME, " +
                "last_out TIME, " +
                "total_hours DECIMAL(5,2), " +
                "status ENUM('Present', 'Half-day', 'Absent') DEFAULT 'Absent', " +
                "UNIQUE KEY unique_summary (roll_number, date)" +
                ")";
        try (Connection conn = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASS);
             PreparedStatement ps = conn.prepareStatement(create)) {
            ps.execute();
            System.out.println("Ensured daily_attendance_summary table exists.");
        } catch (SQLException e) {
            System.err.println("❌ Could not create daily_attendance_summary table:");
            e.printStackTrace();
        }
    }

    private static boolean recordPunchAndUpdateSummary(String nameWithRoll, String imagePath) {
        String name = nameWithRoll.split(" \\(")[0].trim();
        String rollStr = nameWithRoll.replaceAll(".*\\((\\d+)\\).*", "$1");
        int roll = Integer.parseInt(rollStr);

        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();
        Timestamp ts = Timestamp.valueOf(now);

        try (Connection conn = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASS)) {
            conn.setAutoCommit(false);

            // 1) Find last punch for today for this roll
            String lastPunchSql = "SELECT punch_type FROM attendance_logs WHERE roll_number = ? AND DATE(punch_time) = ? ORDER BY punch_time DESC LIMIT 1";
            String nextPunchType;
            try (PreparedStatement ps = conn.prepareStatement(lastPunchSql)) {
                ps.setInt(1, roll);
                ps.setDate(2, java.sql.Date.valueOf(today));
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        nextPunchType = "IN"; // first punch of the day
                    } else {
                        String lastType = rs.getString("punch_type");
                        nextPunchType = "IN".equals(lastType) ? "OUT" : "IN";
                    }
                }
            }

            // 2) Insert new punch log
            String insertLogSql = "INSERT INTO attendance_logs (name, roll_number, punch_time, punch_type, image_path) VALUES (?, ?, ?, ?, ?)";
            try (PreparedStatement psIns = conn.prepareStatement(insertLogSql)) {
                psIns.setString(1, name);
                psIns.setInt(2, roll);
                psIns.setTimestamp(3, ts);
                psIns.setString(4, nextPunchType);
                psIns.setString(5, imagePath);
                psIns.executeUpdate();
            }

            // 3) Fetch all punches for today to calculate total hours
            String fetchAllSql = "SELECT punch_time, punch_type FROM attendance_logs WHERE roll_number = ? AND DATE(punch_time) = ? ORDER BY punch_time ASC";
            List<LocalDateTime> inTimes = new ArrayList<>();
            List<LocalDateTime> outTimes = new ArrayList<>();
            try (PreparedStatement psFetch = conn.prepareStatement(fetchAllSql)) {
                psFetch.setInt(1, roll);
                psFetch.setDate(2, java.sql.Date.valueOf(today));
                try (ResultSet rs = psFetch.executeQuery()) {
                    while (rs.next()) {
                        Timestamp punchTime = rs.getTimestamp("punch_time");
                        String punchType = rs.getString("punch_type");
                        if ("IN".equalsIgnoreCase(punchType)) inTimes.add(punchTime.toLocalDateTime());
                        else outTimes.add(punchTime.toLocalDateTime());
                    }
                }
            }

            // 4) Calculate total worked hours from paired IN/OUT punches
            double totalHours = 0.0;
            LocalDateTime firstIn = null;
            LocalDateTime lastOut = null;

            LocalDateTime currentIn = null;
            for (int i = 0; i < inTimes.size(); i++) {
                LocalDateTime inTime = inTimes.get(i);
                LocalDateTime outTime = null;
                if (i < outTimes.size()) {
                    outTime = outTimes.get(i);
                }

                if (firstIn == null) firstIn = inTime;
                if (outTime != null) {
                    lastOut = outTime;
                    Duration dur = Duration.between(inTime, outTime);
                    double hrs = dur.toMinutes() / 60.0;
                    if (hrs > 0) totalHours += hrs;
                }
            }

            // 5) Determine status
            String status = "Absent";
            if (totalHours >= 8.0) status = "Present";
            else if (totalHours >= 4.0) status = "Half-day";

            // 6) Upsert daily summary
            String upsertSummarySql = "INSERT INTO daily_attendance_summary (name, roll_number, date, first_in, last_out, total_hours, status) " +
                    "VALUES (?, ?, ?, ?, ?, ?, ?) " +
                    "ON DUPLICATE KEY UPDATE " +
                    "first_in = IF(first_in IS NULL, VALUES(first_in), first_in), " +
                    "last_out = VALUES(last_out), total_hours = VALUES(total_hours), status = VALUES(status)";

            try (PreparedStatement psUpsert = conn.prepareStatement(upsertSummarySql)) {
                psUpsert.setString(1, name);
                psUpsert.setInt(2, roll);
                psUpsert.setDate(3, java.sql.Date.valueOf(today));
                if (firstIn != null) psUpsert.setTime(4, Time.valueOf(firstIn.toLocalTime())); else psUpsert.setNull(4, Types.TIME);
                if (lastOut != null) psUpsert.setTime(5, Time.valueOf(lastOut.toLocalTime())); else psUpsert.setNull(5, Types.TIME);
                psUpsert.setDouble(6, Math.round(totalHours * 100.0) / 100.0);
                psUpsert.setString(7, status);
                psUpsert.executeUpdate();
            }

            conn.commit();

            // 7) Speak summary to user
            if ("OUT".equals(nextPunchType)) {
                speak(String.format("Thank you %s. Your punch out is recorded. Total hours today: %.2f. Status: %s", name, totalHours, status));
                System.out.printf("OUT recorded for %s | Total hrs: %.2f | Status: %s%n", name, totalHours, status);
            } else {
                speak(String.format("Welcome %s. Punch in recorded at %s", name, now.format(DateTimeFormatter.ofPattern("hh:mm a"))));
                System.out.printf("IN recorded for %s at %s%n", name, now.format(DateTimeFormatter.ofPattern("HH:mm:ss")));
            }

            return true;

        } catch (SQLException e) {
            e.printStackTrace();
            speak("Database error occurred while recording attendance.");
        } catch (Exception e) {
            e.printStackTrace();
            speak("Unexpected error occurred.");
        }
        return false;
    }

    private static void speak(String message) {
        try {
            System.setProperty("freetts.voices",
                    "com.sun.speech.freetts.en.us.cmu_us_kal.KevinVoiceDirectory");
            Voice voice = VoiceManager.getInstance().getVoice("kevin16");
            if (voice != null) {
                voice.allocate();
                voice.speak(message);
                voice.deallocate();
            } else {
                System.err.println("❌ Kevin voice not found.");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
