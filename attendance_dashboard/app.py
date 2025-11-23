from flask import Flask, render_template
import mysql.connector
from datetime import datetime

app = Flask(__name__)

def calculate_status(total_hours):
    if total_hours >= 8:
        return 'Present'
    elif total_hours >= 4:
        return 'Half-day'
    else:
        return 'Absent'

def update_daily_attendance_summary():
    conn = mysql.connector.connect(
        host='localhost',
        user='root',
        password='Harsh@123',
        database='attendance_db'
    )
    cursor = conn.cursor()

    cursor.execute("""
        SELECT DISTINCT roll_number, name, DATE(punch_time) AS att_date
        FROM attendance_logs
    """)
    users_dates = cursor.fetchall()

    for roll_number, name, att_date in users_dates:
        cursor.execute("""
            SELECT 
                MIN(CASE WHEN punch_type = 'in' THEN TIME(punch_time) END) AS first_in,
                MAX(CASE WHEN punch_type = 'out' THEN TIME(punch_time) END) AS last_out
            FROM attendance_logs
            WHERE roll_number = %s AND DATE(punch_time) = %s
        """, (roll_number, att_date))
        result = cursor.fetchone()
        first_in, last_out = result

        if first_in and last_out:
            fmt = '%H:%M:%S'
            tdelta = datetime.strptime(str(last_out), fmt) - datetime.strptime(str(first_in), fmt)
            total_hours = round(tdelta.total_seconds() / 3600, 2)
            status = calculate_status(total_hours)
        else:
            total_hours = 0
            status = 'Absent'

        cursor.execute("""
            INSERT INTO daily_attendance_summary
            (name, roll_number, date, first_in, last_out, total_hours, status)
            VALUES (%s, %s, %s, %s, %s, %s, %s)
            ON DUPLICATE KEY UPDATE
                first_in = VALUES(first_in),
                last_out = VALUES(last_out),
                total_hours = VALUES(total_hours),
                status = VALUES(status),
                name = VALUES(name)
        """, (name, roll_number, att_date, first_in, last_out, total_hours, status))
        conn.commit()

    cursor.close()
    conn.close()
    print("Daily attendance summary updated successfully.")

def get_attendance_data():
    conn = mysql.connector.connect(
        host='localhost',
        user='root',
        password='Harsh@123',
        database='attendance_db'
    )
    cursor = conn.cursor()
    cursor.execute("""
        SELECT 
            l.name, 
            l.roll_number, 
            DATE(l.punch_time) AS attendance_date, 
            TIME(l.punch_time) AS punch_time, 
            l.punch_type, 
            l.image_path,
            s.status
        FROM attendance_logs l
        LEFT JOIN daily_attendance_summary s
          ON l.roll_number = s.roll_number AND DATE(l.punch_time) = s.date
        ORDER BY l.punch_time DESC
    """)
    data = cursor.fetchall()
    cursor.close()
    conn.close()

    normalized_data = []
    for row in data:
        row = list(row)
        if row[5]:
            row[5] = row[5].replace('\\', '/')
        normalized_data.append(row)
    return normalized_data

@app.route("/")
def index():
    records = get_attendance_data()
    return render_template("index.html", records=records)

if __name__ == "__main__":
    update_daily_attendance_summary()
    app.run(debug=True)
