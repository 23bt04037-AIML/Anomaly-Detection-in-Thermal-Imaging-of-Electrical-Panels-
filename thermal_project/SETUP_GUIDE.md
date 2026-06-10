# 🔥 Thermal Panel Anomaly Detection System
## Complete Setup Guide (Windows / Linux)

---

## 📁 Project Structure

```
thermal-dashboard/
├── pom.xml                          ← Maven build file
├── thermal_detection.sql            ← MySQL schema (run once)
├── predict.py                       ← Python detection script
├── train_model.py                   ← Python model training script
├── _annotations.csv                 ← Your Roboflow dataset annotations
├── index.html                       ← Standalone web dashboard
├── lib/
│   └── opencv-4.7.0-0.jar           ← OpenCV Java bindings
├── src/main/
│   ├── java/com/example/thermal/
│   │   ├── Main.java                ← App entry point
│   │   ├── LoginController.java     ← Login / Register logic
│   │   ├── DashboardController.java ← Main dashboard logic
│   │   ├── AdminController.java     ← Admin panel logic
│   │   ├── DatabaseManager.java     ← MySQL connection
│   │   ├── User.java / UserDAO.java ← User model + DB queries
│   │   ├── DetectionDAO.java        ← Detection DB queries
│   │   ├── ReportGenerator.java     ← HTML report generation
│   │   ├── PythonBridgeService.java ← Java→Python subprocess call
│   │   ├── Annotation.java          ← Bounding-box annotation model
│   │   ├── AnnotationDetectionService.java ← CSV annotation loader
│   │   ├── AnomalyDetector.java     ← Detection dispatcher
│   │   ├── ImageProcessor.java      ← OpenCV image processing
│   │   ├── ImageUtils.java          ← Mat ↔ JavaFX Image conversion
│   │   ├── Result.java              ← Detection result model
│   │   ├── Detection.java           ← Single bounding-box detection
│   │   ├── ThermalFeatures.java     ← Image feature container
│   │   ├── ValidationResult.java    ← Validation wrapper
│   │   └── Validator.java           ← Input validation
│   └── resources/com/example/thermal/
│       ├── login.fxml               ← Login screen UI
│       ├── dashboard.fxml           ← Main dashboard UI
│       ├── admin.fxml               ← Admin panel UI
│       └── dashboard.css            ← Shared stylesheet
```

---

## 🖥️ Prerequisites

| Software     | Version   | Download |
|---|---|---|
| Java JDK     | 21+       | https://adoptium.net |
| Maven        | 3.8+      | https://maven.apache.org/download.cgi |
| MySQL        | 8.0+      | https://dev.mysql.com/downloads/mysql/ |
| Python       | 3.9+      | https://www.python.org/downloads/ |
| OpenCV (Java)| 4.7.0     | https://opencv.org/releases/ |

---

## 🔧 Step 1 — Install Java JDK 21

### Windows:
1. Download **Temurin JDK 21** from https://adoptium.net
2. Run the installer (use defaults)
3. Verify: open Command Prompt → `java -version`

### Linux (Ubuntu/Debian):
```bash
sudo apt update
sudo apt install openjdk-21-jdk maven -y
java -version
```

---

## 🔧 Step 2 — Install Maven

### Windows:
1. Download from https://maven.apache.org/download.cgi → **Binary zip**
2. Extract to `C:\maven`
3. Add `C:\maven\bin` to your PATH environment variable
4. Verify: `mvn -version`

### Linux:
```bash
sudo apt install maven -y
mvn -version
```

---

## 🔧 Step 3 — Install MySQL 8

### Windows:
1. Download MySQL Installer from https://dev.mysql.com/downloads/installer/
2. Choose **Developer Default** → Next → Execute
3. During setup: set root password (remember it!)
4. Verify: open MySQL Workbench or MySQL Shell

### Linux:
```bash
sudo apt install mysql-server -y
sudo systemctl start mysql
sudo mysql_secure_installation   # follow prompts, set root password
```

### Create the database:
```bash
# Windows (MySQL Shell or cmd):
mysql -u root -p

# Linux:
sudo mysql -u root -p
```

Then paste this SQL:
```sql
SOURCE /path/to/thermal_detection.sql;
-- OR copy-paste the SQL file contents directly
```

**OR** just run:
```bash
mysql -u root -p < thermal_detection.sql
```

---

## 🔧 Step 4 — Install Python + Dependencies

### Windows:
1. Download Python 3.11 from https://www.python.org/downloads/
2. ✅ Check "Add Python to PATH" during install
3. Open Command Prompt:
```cmd
pip install opencv-python numpy pandas scikit-learn joblib matplotlib seaborn
```

### Linux:
```bash
sudo apt install python3 python3-pip -y
pip3 install opencv-python numpy pandas scikit-learn joblib matplotlib seaborn
```

---

## 🔧 Step 5 — Set Up OpenCV for Java

### Option A: Use the Maven dependency (easiest)
The `pom.xml` already includes the OpenCV Maven JAR via `lib/opencv-4.7.0-0.jar`.
Download it:
```
https://github.com/openpnp/opencv/releases/tag/4.7.0-0
```
Download `opencv-4.7.0-0.jar` and place it in the `lib/` folder.

### Option B: Build from source (advanced)
Follow https://docs.opencv.org/4.x/d9/d52/tutorial_java_dev_intro.html

### Place the native library:

**Windows** – copy `opencv_java470.dll` to `lib/` folder  
(found in OpenCV release → build/java/x64/)

**Linux** – copy `libopencv_java470.so` to `lib/` folder:
```bash
find /usr -name "libopencv_java*" 2>/dev/null
# or after building OpenCV: cp build/lib/libopencv_java470.so lib/
```

---

## 🔧 Step 6 — Configure Database Password

Open:
```
src/main/java/com/example/thermal/DatabaseManager.java
```

Find line:
```java
private static final String DEFAULT_PASS = "";
```

Change `""` to your MySQL root password:
```java
private static final String DEFAULT_PASS = "your_password_here";
```

**OR** pass it as a JVM argument (safer):
```bash
mvn javafx:run -Ddb.password=your_password_here
```

---

## 🔧 Step 7 — Place Your Dataset Files

Copy these to the **project root** (same folder as `pom.xml`):
```
thermal-dashboard/
├── _annotations.csv      ← your Roboflow annotations CSV
├── your_images/          ← your thermal image dataset
│   ├── image001.jpg
│   ├── image002.png
│   └── ...
```

The `_annotations.csv` must follow the Roboflow format:
```
filename,width,height,class,xmin,ymin,xmax,ymax
image001.jpg,640,480,hotspot,120,80,200,160
```

---

## 🚀 Step 8 — Run the Application

### Build & Run:
```bash
cd thermal-dashboard

# Download Maven dependencies + compile + run
mvn clean javafx:run
```

### First Login:
- Username: `admin`
- Password: `admin123`

---

## 🤖 Step 9 — Train the Python Model (Optional)

First run the DIP processing notebook or script to generate `features.csv`:
```bash
jupyter notebook naisargi_dip_processing.ipynb
# Run all cells — this creates features.csv
```

Then train the model:
```bash
python train_model.py --features features.csv --output thermal_model.pkl
```

The model will be auto-loaded by `predict.py` on next run.

---

## 🌐 Step 10 — Use the Web Dashboard (Alternative)

If you prefer the browser-based version (no Java needed):
1. Place `index.html` and `_annotations.csv` in the same folder
2. Serve with any web server:
```bash
python3 -m http.server 8080
# Open: http://localhost:8080
```
> Note: The web dashboard works in Chrome/Firefox but cannot save to MySQL.

---

## 🐛 Troubleshooting

### "OpenCV not loaded — running in mock mode"
- Ensure `lib/opencv-4.7.0-0.jar` exists
- Ensure native `.dll` (Windows) or `.so` (Linux) is in `lib/`
- App still works in mock mode (shows placeholder results)

### "Database: Offline"
- MySQL not running? Start it: `sudo systemctl start mysql` (Linux) or via Services (Windows)
- Wrong password? Edit `DatabaseManager.java` or pass `-Ddb.password=...`
- App still works offline — results show in UI but aren't saved to DB

### "Could not load _annotations.csv"
- CSV must be in the project root folder (same level as `pom.xml`)
- Check the filename is exactly `_annotations.csv`
- Without it, the app falls back to threshold-based detection

### "JavaFX: No toolkit found"
- Make sure `pom.xml` profiles are selecting the right OS classifier
- Try: `mvn javafx:run -P win` (Windows) or `-P linux` (Linux)

### Maven build fails
```bash
mvn dependency:resolve    # Downloads all dependencies
mvn clean compile         # Just compile without running
```

---

## 📸 Application Flow

```
User Login
    ↓
Upload Thermal Image (PNG/JPG)
    ↓
Enter Panel ID (e.g. Panel-A1)
    ↓
Click Analyze
    ↓
Java reads _annotations.csv
    ↓  (if no annotations found)
Java calls predict.py via ProcessBuilder
    ↓
Python: preprocess → extract features → detect
    ↓
JSON result returned to Java
    ↓
Display: Original | Annotated image
Display: Status | Severity | Fault info
Save to MySQL
Update history table & summary cards
    ↓
Export HTML Report or CSV
```

---

## 👤 Default Accounts

| Username | Password  | Role  |
|---|---|---|
| admin    | admin123  | admin |

Create more accounts via the Register tab or Admin Panel.

---

## 🏆 Project Summary

| Layer      | Technology |
|---|---|
| UI         | JavaFX 21 + FXML + CSS |
| Logic      | Java 21 |
| Database   | MySQL 8 + JDBC |
| Detection  | OpenCV 4.7 (Java) |
| ML/Python  | Python 3 + scikit-learn + joblib |
| Image Proc | OpenCV (Python) — preprocessing, heatmap, ROI |
| ML Models  | Random Forest, Isolation Forest, Z-Score, K-Means, One-Class SVM |
| Report     | HTML (generated by Java) |
| Packaging  | Maven 3.8 |
