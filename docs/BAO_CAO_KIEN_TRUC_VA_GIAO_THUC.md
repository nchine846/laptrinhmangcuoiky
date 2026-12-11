# Báo Cáo Kiến Trúc, Giao Thức & Kiểm Thử — Game Cờ Caro Online (Java Socket TCP/UDP + MySQL Workbench)

---

## 1. Sơ đồ Kiến trúc Hệ thống

### 1.1. Mô hình triển khai 3-Tier (Client ↔ Game Server ↔ Database Server)

```mermaid
flowchart LR
    subgraph Tier1["Tier 1: Presentation (Clients trong mạng LAN)"]
        C1["CaroClient A<br/>(Java Swing GUI + SocketClient)"]
        C2["CaroClient B<br/>(Java Swing GUI + SocketClient)"]
        C3["CaroClient N<br/>(Java Swing GUI + SocketClient)"]
    end

    subgraph Tier2["Tier 2: Application / Game Server"]
        S["CaroServer<br/>TCP :5000 (ThreadPool)<br/>UDP :5001 (LAN Discovery)"]
    end

    subgraph Tier3["Tier 3: Data Tier (MySQL Workbench)"]
        DB[("MySQL Server :3306<br/>Database: caro_db<br/>(users, matches)")]
    end

    C1 <-->|"TCP Socket (NDJSON)<br/>UDP Broadcast (:5001)"| S
    C2 <-->|"TCP Socket (NDJSON)<br/>UDP Broadcast (:5001)"| S
    C3 <-->|"TCP Socket (NDJSON)"| S
    S <-->|"JDBC (PreparedStatement)"| DB
```

### 1.2. Cấu trúc mã nguồn 3-Layer phía Server (`CaroServer`)

```mermaid
flowchart TD
    L1["Layer 1: Network / Handler<br/>CaroServer, ClientHandler, LanDiscoveryServer"]
    L2["Layer 2: Service / GameLogic<br/>AuthService, RoomManager, GameRoom, GameEngine, EloCalculator"]
    L3["Layer 3: Data Access Object (DAO)<br/>DatabaseConnection, UserDAO, MatchDAO"]
    DB[("MySQL Server (caro_db)")]

    L1 --> L2
    L2 --> L3
    L3 --> DB
```

- **Đa luồng & Đồng bộ hóa**:
  - `CaroServer` dùng `ExecutorService` (`newFixedThreadPool`) để cấp phát `ClientHandler` xử lý song song cho từng kết nối Client.
  - `AuthService` dùng `ConcurrentHashMap<Integer, ClientHandler>` chống đăng nhập trùng tài khoản.
  - `RoomManager` dùng `ConcurrentHashMap<String, GameRoom>` kết hợp `synchronized` ở `joinRoom()` / `quickMatch()` / `createRoom()` để chống **Race Condition** khi 2 người bấm vào cùng 1 phòng tại cùng một thời điểm.
  - `GameRoom` dùng `ScheduledExecutorService` chạy đồng hồ đếm ngược **30 giây/lượt** và đồng bộ hóa `handleMove()`, `handleSurrender()`, `handlePlayerExit()` bằng `synchronized`.
- **Luồng dữ liệu & UI phía Client**:
  - `SocketClient` đọc dữ liệu trên luồng nền `Caro-Socket-Listener`, mọi cập nhật giao diện đều đưa về **Swing Event Dispatch Thread (EDT)** qua `SwingUtilities.invokeLater(...)` nên ứng dụng không bao giờ bị đơ.

---

## 2. Bảng Mô Tả Giao Thức Gói Tin (Application-Layer Protocol Spec)

- **Định dạng truyền tải**: **NDJSON** (Newline-Delimited JSON) mã hóa **UTF-8** qua TCP (`BufferedReader` / `PrintWriter`), mỗi dòng là một gói tin JSON theo cấu trúc:
  ```json
  {"type": "<MESSAGE_TYPE>", "payload": { ... }}
  ```

### 2.1. Gói tin từ Client gửi lên Server (`Client → Server`)

| Lệnh (`type`) | Tham số trong `payload` | Mô tả chức năng |
| :--- | :--- | :--- |
| `REGISTER` | `username`, `password` | Đăng ký tài khoản mới (Server băm mật khẩu bằng BCrypt trước khi lưu). |
| `LOGIN` | `username`, `password` | Đăng nhập vào hệ thống, kiểm tra chống đăng nhập trùng phiên. |
| `LOGOUT` | *(rỗng)* | Đăng xuất tài khoản hiện tại. |
| `PROFILE` | *(rỗng)* | Yêu cầu lấy lại thông tin cá nhân mới nhất (`elo`, `wins`, `losses`, `draws`). |
| `LIST_ROOMS` | *(rỗng)* | Yêu cầu danh sách phòng đang mở và số người online. |
| `CREATE_ROOM` | `roomName`, `boardSize` (`15`/`20`), `turnSeconds` (`15..60`), `gameRule` (`FREE_STYLE`/`BLOCK_TWO_ENDS`), `eloBet` (`0..500`), `password` (tùy chọn) | Tạo phòng chơi tùy chỉnh (kích thước bàn cờ, thời gian lượt, luật chơi, mức cược Elo, mật khẩu phòng). |
| `JOIN_ROOM` | `roomId`, `password` (nếu có khóa) | Tham gia phòng đang chờ (người vào sau cầm quân `O`, tự động bắt đầu trận). |
| `SPECTATE_ROOM` | `roomId`, `password` (nếu có khóa) | Vào theo dõi trực tiếp trận đấu với vai trò khán giả (Spectator). |
| `QUICK_MATCH` | *(rỗng)* | Ghép trận nhanh (tự vào phòng công khai đang chờ đầu tiên, nếu không có thì tự tạo phòng). |
| `LEAVE_ROOM` | *(rỗng)* | Rời khỏi phòng chơi (hoặc ngừng theo dõi nếu là khán giả). |
| `MOVE` | `row`, `col` | Gửi tọa độ nước đi lên Server để kiểm tra hợp lệ và cập nhật bàn cờ. |
| `HINT_REQUEST` | *(rỗng)* | Yêu cầu AI trên Server gợi ý nước đi tối ưu (tối đa 2 lần/trận, chỉ dùng khi tới lượt). |
| `CHAT` | `message` | Gửi tin nhắn chat thời gian thực trong phòng chơi. |
| `SURRENDER` | *(rỗng)* | Xin đầu hàng ván đấu hiện tại. |
| `REMATCH_REQUEST` | *(rỗng)* | Gửi yêu cầu chơi lại sau khi kết thúc ván. |
| `REMATCH_RESPONSE` | `accepted` (`true`/`false`) | Đồng ý hoặc từ chối lời mời chơi lại của đối thủ. |
| `LEADERBOARD` | *(rỗng)* | Lấy Top 20 bảng xếp hạng theo điểm Elo giảm dần. |
| `MATCH_HISTORY` | *(rỗng)* | Lấy 20 trận đấu gần nhất của người chơi hiện tại. |
| `PING` | *(rỗng)* | Gói tin Heartbeat định kỳ (15 giây/lần) kiểm tra trạng thái kết nối. |

### 2.2. Gói tin từ Server trả về Client (`Server → Client`)

| Lệnh (`type`) | Tham số trong `payload` | Mô tả chức năng |
| :--- | :--- | :--- |
| `REGISTER_OK` | `message` | Đăng ký thành công. |
| `LOGIN_OK` | `id`, `username`, `wins`, `losses`, `draws`, `elo` | Đăng nhập thành công kèm thông tin người chơi. |
| `PROFILE_DATA` | `id`, `username`, `wins`, `losses`, `draws`, `elo` | Dữ liệu hồ sơ mới nhất sau khi đấu xong. |
| `ROOM_LIST` | `rooms[]`, `onlineCount` | Danh sách phòng hiện có (`roomId`, `roomName`, `hostName`, `playerCount`, `status`). |
| `ROOM_CREATED` | `roomId`, `roomName` | Xác nhận tạo phòng thành công, chuyển vào màn hình chờ đối thủ. |
| `ROOM_JOINED` | `roomId`, `roomName` | Xác nhận đã vào phòng. |
| `ROOM_LEFT` | `roomId` | Xác nhận đã rời phòng, quay lại Sảnh chờ. |
| `GAME_START` | `roomId`, `roomName`, `boardSize`, `turnSeconds`, `maxHints`, `yourSymbol`, `currentTurn`, `playerX`, `playerXElo`, `playerO`, `playerOElo` | Bắt đầu ván đấu mới cho cả 2 người chơi. |
| `SPECTATE_START` | `roomId`, `roomName`, `boardSize`, `remainingSeconds`, `status`, `currentTurn`, `playerX`, `playerO`, `moves[]` | Đồng bộ toàn bộ trạng thái bàn cờ hiện tại cho khán giả mới vào theo dõi. |
| `MOVE_ACK` | `roomId`, `row`, `col`, `symbol`, `nextTurn` | Xác nhận nước đi hợp lệ cho người vừa đánh. |
| `OPPONENT_MOVE` | `roomId`, `row`, `col`, `symbol`, `nextTurn` | Gửi nước đi mới cho đối thủ và toàn bộ khán giả đang theo dõi. |
| `HINT_RESPONSE` | `roomId`, `row`, `col`, `remainingHints`, `maxHints` | Trả về tọa độ nước đi gợi ý tối ưu (chỉ gửi riêng cho người yêu cầu). |
| `TURN_TIMER` | `roomId`, `currentTurn`, `remainingSeconds` | Đồng bộ số giây còn lại của lượt hiện tại (30s → 0s). |
| `CHAT_MESSAGE` | `roomId`, `sender`, `message` | Hiển thị tin nhắn chat trong phòng. |
| `GAME_OVER` | `roomId`, `draw`, `winner`, `loser`, `resultType`, `reason`, `winnerNewElo`, `winnerEloDelta`, `loserNewElo`, `loserEloDelta`, `winningCells[]` | Thông báo kết thúc ván, tô sáng 5 ô chiến thắng và cập nhật Elo. |
| `REMATCH_OFFER` | `roomId`, `from` | Thông báo đối thủ muốn mời chơi lại. |
| `REMATCH_DECLINED` | `roomId`, `message` | Thông báo đối thủ đã từ chối chơi lại. |
| `LEADERBOARD_DATA` | `players[]` | Danh sách Top người chơi theo Elo. |
| `HISTORY_DATA` | `matches[]` | Danh sách lịch sử trận đấu của tài khoản hiện tại. |
| `ERROR` | `message` | Thông báo lỗi (sai mật khẩu, phòng đã đầy, đi sai lượt, ô đã có quân...). |
| `PONG` | `ts` | Phản hồi Heartbeat. |

### 2.3. Giao thức UDP Broadcast mở rộng (LAN Discovery — Cổng UDP 5001)

| Hướng | Nội dung gói tin (UTF-8 Text) | Mô tả |
| :--- | :--- | :--- |
| `Client → LAN (Broadcast)` | `CARO_DISCOVER` | Client gửi quảng bá tìm Server trong mạng LAN. |
| `Server → Client` | `CARO_SERVER|<serverName>|<tcpPort>` | Server phản hồi tên và cổng TCP; Client lấy IP từ `DatagramPacket.getAddress()`. |

---

## 3. Sơ đồ Tuần tự (Sequence Diagram) — Luồng Đánh Cờ

```mermaid
sequenceDiagram
    actor ClientA as Client A (Quân X)
    participant Server as CaroServer (GameRoom + GameEngine)
    participant DB as MySQL (caro_db)
    actor ClientB as Client B (Quân O)

    Note over ClientA,ClientB: Phòng đã đủ 2 người — Server bắt đầu trận đấu
    Server->>ClientA: GAME_START (yourSymbol="X", currentTurn="X", turnSeconds=30)
    Server->>ClientB: GAME_START (yourSymbol="O", currentTurn="X", turnSeconds=30)

    loop Mỗi giây (ScheduledExecutorService)
        Server-->>ClientA: TURN_TIMER (currentTurn="X", remainingSeconds)
        Server-->>ClientB: TURN_TIMER (currentTurn="X", remainingSeconds)
    end

    ClientA->>Server: MOVE (row=7, col=7)
    Server->>Server: GameEngine.makeMove(7, 7, 'X')<br/>(Kiểm tra đúng lượt, ô trống, thắng/hòa)

    alt Nước đi hợp lệ & Chưa kết thúc
        Server->>ClientA: MOVE_ACK (row=7, col=7, symbol="X", nextTurn="O")
        Server->>ClientB: OPPONENT_MOVE (row=7, col=7, symbol="X", nextTurn="O")
        Server->>Server: Reset Turn Timer 30s cho quân O
    else Nước đi tạo thành 5 quân liên tiếp (Thắng)
        Server->>ClientA: MOVE_ACK (row=7, col=7, symbol="X", nextTurn="")
        Server->>ClientB: OPPONENT_MOVE (row=7, col=7, symbol="X", nextTurn="")
        Server->>Server: Hủy Turn Timer & Tính Elo mới (K=32)
        Server->>DB: UPDATE users (wins/losses/elo) & INSERT INTO matches
        Server->>ClientA: GAME_OVER (winner="A", winningCells=[...], newElo)
        Server->>ClientB: GAME_OVER (winner="A", winningCells=[...], newElo)
    else Nước đi không hợp lệ (Sai lượt / Trùng ô)
        Server->>ClientA: ERROR ("Chưa tới lượt của bạn" / "Ô này đã có quân cờ")
    end
```

---

## 4. Kịch bản Kiểm thử (Testing Checklist)

| STT | Kịch bản kiểm thử | Cách thực hiện | Kết quả mong đợi |
| :--- | :--- | :--- | :--- |
| 1 | **Quét Server LAN (UDP)** | Chạy `CaroServer` trên Máy 1; trên Máy 2 mở `CaroClient` và bấm **Quét LAN (UDP)**. | Client tự động tìm thấy IP của Máy 1 và cổng `5000`. |
| 2 | **Đăng ký & Đăng nhập** | Đăng ký 2 tài khoản (`player1`, `player2`), thử đăng nhập sai mật khẩu, thử đăng nhập trùng 1 tài khoản ở 2 cửa sổ. | Mật khẩu được lưu dạng BCrypt trong bảng `users` (xem trên MySQL Workbench). Báo lỗi khi sai mật khẩu hoặc đăng nhập trùng. |
| 3 | **Race Condition khi vào phòng** | Máy 1 tạo phòng; Máy 2 và Máy 3 bấm **Vào phòng** cùng lúc. | Chỉ 1 máy vào được và bắt đầu trận, máy còn lại nhận thông báo *"Phòng đã đầy hoặc đang trong trận đấu"*. |
| 4 | **Đánh cờ & Thắng 5 quân** | Đánh đủ 5 quân ngang/dọc/chéo. | Highlight đúng 5 ô thắng + vẽ đường nối, cập nhật Elo trong bảng `users` và lưu 1 dòng mới vào bảng `matches`. |
| 5 | **Hết giờ lượt (Turn Timer 30s)** | Để 1 người không đánh quá 30 giây. | Đồng hồ đếm về `0s`, Server tự xử thua `TIMEOUT` và cộng điểm cho đối thủ. |
| 6 | **Đóng đột ngột / Rút mạng giữa ván** | Đang đánh dở thì tắt Wi-Fi hoặc kill cửa sổ của 1 Client. | Server bắt `SocketException`/`EOFException`, tự động gửi `GAME_OVER` (`DISCONNECT`) xử thắng cho người ở lại, cập nhật CSDL và tự hủy phòng khi trống. |
