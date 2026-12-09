# Game Cờ Caro Online — Java Socket (TCP/UDP) & MySQL Workbench

Đồ án cuối kỳ môn **Lập trình Mạng** xây dựng theo mô hình **3-Tier** (`CaroClient` ↔ `CaroServer` ↔ `MySQL Server`) và kiến trúc **3-Layer** phía Server (`Network/Handler` → `Service/GameLogic` → `DAO`).

## Cấu trúc thư mục

```text
CuoiKy/
├── pom.xml                                    # Maven Parent POM (Java 11)
├── database/
│   └── caro_db.sql                            # Script tạo CSDL chạy trực tiếp trên MySQL Workbench
├── docs/
│   └── BAO_CAO_KIEN_TRUC_VA_GIAO_THUC.md      # Sơ đồ 3-Tier, Bảng Protocol Spec, Sequence Diagram, Checklist kiểm thử
├── CaroServer/                                # Module Game Server (TCP :5000 + UDP Discovery :5001)
│   ├── pom.xml
│   └── src/main/resources/server.properties   # File cấu hình cổng & tài khoản MySQL Workbench
└── CaroClient/                                # Module Game Client (Java Swing GUI)
    └── pom.xml
```

---

## Bước 1: Thiết lập Cơ sở dữ liệu bằng MySQL Workbench (Không dùng Docker)

1. Mở **MySQL Workbench** và đăng nhập vào kết nối MySQL cục bộ (`localhost:3306`, thường là user `root`).
2. Chọn **File → Open SQL Script...** và mở file [`database/caro_db.sql`](database/caro_db.sql).
3. Nhấn biểu tượng tia sét (**Execute**) hoặc `Ctrl + Shift + Enter` để tạo database `caro_db` cùng 2 bảng `users` và `matches`.
4. Kiểm tra mật khẩu MySQL trong file [`CaroServer/src/main/resources/server.properties`](CaroServer/src/main/resources/server.properties):
   ```properties
   db.url=jdbc:mysql://localhost:3306/caro_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Ho_Chi_Minh&characterEncoding=UTF-8
   db.username=root
   db.password=123456
   ```
   > **Mẹo:** Sau khi build ra `CaroServer.jar`, bạn chỉ cần đặt 1 file `server.properties` cùng thư mục với `CaroServer.jar` để đổi mật khẩu MySQL mà không cần biên dịch lại code.

---

## Bước 2: Biên dịch & Đóng gói JAR (Maven)

Mở Terminal / PowerShell tại thư mục gốc dự án và chạy:

```powershell
mvn clean test package
```

Sau khi build thành công, bạn sẽ có 2 file JAR chạy độc lập:
- `CaroServer/target/CaroServer.jar`
- `CaroClient/target/CaroClient.jar`

---

## Bước 3: Chạy chương trình

### Chạy Server (Máy chủ)
```powershell
java -jar CaroServer/target/CaroServer.jar
```
Khi khởi động thành công, màn hình console sẽ in ra cổng TCP (`5000`), cổng UDP (`5001`) và **địa chỉ IP mạng LAN** của máy chủ (ví dụ `192.168.1.15`).

### Chạy Client (Mở 2 hoặc nhiều cửa sổ để đấu với nhau)
```powershell
java -jar CaroClient/target/CaroClient.jar
```
- Nếu chạy trên cùng 1 máy: giữ nguyên `Server IP = localhost`, `Port = 5000`.
- Nếu chạy trên các máy khác trong cùng mạng LAN: nhấn nút **"Quét LAN (UDP)"** để tự động tìm IP Server, hoặc nhập tay IP mạng LAN của máy chủ.

---

## Bước 4: Mở Windows Firewall khi chạy nhiều máy trong mạng LAN

Trên máy chạy `CaroServer`, mở PowerShell với quyền **Administrator** và chạy 2 lệnh sau để cho phép các máy Client khác kết nối vào cổng TCP `5000` và quét LAN qua UDP `5001`:

```powershell
New-NetFirewallRule -DisplayName "Caro Server TCP 5000" -Direction Inbound -Protocol TCP -LocalPort 5000 -Action Allow
New-NetFirewallRule -DisplayName "Caro Server UDP 5001" -Direction Inbound -Protocol UDP -LocalPort 5001 -Action Allow
```
