# Mô hình dữ liệu đề xuất

> Trạng thái: database CareerPath đã áp dụng `setup.sql`, `V002`, `V003`, `V004`; D-01…D-03 đã được chốt. Phase 5 dùng schema hiện có và bổ sung ràng buộc qua [`V005__cart_package_uniqueness.sql`](../../database/migrations/V005__cart_package_uniqueness.sql). Chạy V005 trên database trước khi dùng Cart.

## ERD khái niệm

```mermaid
erDiagram
    ACCOUNTS ||--o{ ACCOUNT_ROLES : has
    ROLES ||--o{ ACCOUNT_ROLES : assigned
    ROLES ||--o{ ROLE_PERMISSIONS : grants
    PERMISSIONS ||--o{ ROLE_PERMISSIONS : included
    CONSULTATION_CATEGORIES ||--o{ CATEGORY_TRANSLATIONS : localized
    CONSULTATION_CATEGORIES ||--o{ CONSULTATION_PACKAGES : groups
    CONSULTANTS ||--o{ CONSULTANT_TRANSLATIONS : localized
    CONSULTANTS ||--o{ CONSULTATION_PACKAGES : assigned
    CONSULTATION_PACKAGES ||--o{ PACKAGE_TRANSLATIONS : localized
    ACCOUNTS ||--o{ SHOPPING_CARTS : owns
    SHOPPING_CARTS ||--o{ SHOPPING_CART_ITEMS : contains
    CONSULTATION_PACKAGES ||--o{ SHOPPING_CART_ITEMS : selected
    ACCOUNTS ||--o{ BOOKINGS : submits
    BOOKINGS ||--|{ BOOKING_ITEMS : contains
    CONSULTATION_PACKAGES ||--o{ BOOKING_ITEMS : snapshots
    CONSULTANTS ||--o{ BOOKING_ITEMS : snapshots
    BOOKINGS ||--o{ BOOKING_STATUS_HISTORY : changes
    ACCOUNTS ||--o{ BOOKING_STATUS_HISTORY : changes_by
```

`BOOKINGS` + `BOOKING_ITEMS` cho phép một booking có một hoặc nhiều dòng dịch vụ. Phase 5 checkout một giỏ thành một booking nhiều item; trạng thái được duyệt ở cấp booking, còn ngày/giờ và ghi chú được lưu riêng ở từng item.

## Bảng và khóa đề xuất

| Bảng | Trường chính (SQL Server) | Khóa/ràng buộc và mục đích |
|---|---|---|
| `accounts` | `id BIGINT IDENTITY`, `email NVARCHAR(254)`, `full_name NVARCHAR(100)`, `password_hash NVARCHAR(100)`, `created_at DATETIME2` | PK; email unique/not null; normalize trim/lowercase trước khi lưu như `AccountService` hiện tại. Giữ nguyên tài khoản hiện hữu. |
| `roles` | `id INT IDENTITY`, `code VARCHAR(50)`, `name NVARCHAR(100)` | PK; `code` unique. Seed `STUDENT`, `ADMIN`; vai trò cụ thể còn chờ duyệt. |
| `permissions` | `id INT IDENTITY`, `code VARCHAR(100)`, `name NVARCHAR(150)` | PK; `code` unique; quyền theo chức năng khi có ma trận quyền. |
| `account_roles` | `account_id BIGINT`, `role_id INT`, `assigned_at DATETIME2` | PK ghép; FK tới accounts/roles. Đăng ký mới chỉ nhận `STUDENT`. |
| `role_permissions` | `role_id INT`, `permission_id INT` | PK ghép; FK tới roles/permissions. |
| `consultation_categories` | `id INT IDENTITY`, `code VARCHAR(50)`, `is_active BIT` | PK; `code` unique. |
| `category_translations` | `category_id INT`, `locale VARCHAR(10)`, `name NVARCHAR(150)`, `description NVARCHAR(1000)` | PK ghép `(category_id, locale)`; hỗ trợ VI/EN. |
| `consultants` | `id INT IDENTITY`, `full_name NVARCHAR(100)`, `is_active BIT` | PK. Specialty/introduction đặt trong bảng dịch. |
| `consultant_translations` | `consultant_id INT`, `locale VARCHAR(10)`, `specialty NVARCHAR(150)`, `introduction NVARCHAR(2000)` | PK ghép `(consultant_id, locale)`. |
| `consultation_packages` | `id INT IDENTITY`, `category_id INT`, `consultant_id INT`, `price DECIMAL(12,2)`, `duration_minutes SMALLINT`, `image_url NVARCHAR(500)`, `is_active BIT`, `is_featured BIT`, `created_at/updated_at DATETIME2` | PK; FK category/consultant; check giá không âm, thời lượng dương. Popular count tính từ booking, không lưu đếm tay. |
| `package_translations` | `package_id INT`, `locale VARCHAR(10)`, `name NVARCHAR(200)`, `description NVARCHAR(2000)` | PK ghép `(package_id, locale)`. |
| `shopping_carts` | `id BIGINT IDENTITY`, `account_id BIGINT`, `status VARCHAR(20)`, `created_at/updated_at DATETIME2` | PK; FK account; V005 unique filtered index bảo đảm tối đa một cart `ACTIVE` mỗi account. |
| `shopping_cart_items` | `id BIGINT IDENTITY`, `cart_id BIGINT`, `package_id INT`, `added_at DATETIME2` | PK; FK cart/package; V005 unique `(cart_id, package_id)`; không có quantity. Lịch được nhập tại checkout và lưu ở booking item. |
| `bookings` | `id BIGINT IDENTITY`, `account_id BIGINT`, `contact_name NVARCHAR(100)`, `contact_email NVARCHAR(254)`, `status VARCHAR(20)`, `created_at/updated_at DATETIME2` | PK; FK account; check status thuộc `PENDING`, `CONFIRMED`, `REJECTED`. Index `(account_id, created_at)` và `(status, created_at)`. |
| `booking_items` | `id BIGINT IDENTITY`, `booking_id BIGINT`, `package_id INT NULL`, `consultant_id INT NULL`, `package_name_snapshot NVARCHAR(200)`, `consultant_name_snapshot NVARCHAR(100)`, `price_snapshot DECIMAL(12,2)`, `duration_snapshot SMALLINT`, `preferred_date DATE`, `preferred_time NVARCHAR(50)`, `note NVARCHAR(255) NULL` | PK; FK booking; FK catalog nullable để giữ lịch sử khi mục catalog ngừng/xóa; snapshots bảo toàn thông tin lúc đặt. |
| `booking_status_history` | `id BIGINT IDENTITY`, `booking_id BIGINT`, `changed_by BIGINT`, `from_status VARCHAR(20) NULL`, `to_status VARCHAR(20)`, `changed_at DATETIME2`, `note NVARCHAR(500) NULL` | PK; FK booking/account; append-only log cho quyết định Admin. Ghi cùng transaction đổi status. |

## Quy tắc toàn vẹn đề xuất

- Mọi truy vấn danh sách phía Student lọc theo `bookings.account_id`; Admin mới xem toàn bộ.
- Checkout tạo booking, toàn bộ item snapshot, history `PENDING` và chuyển cart `CONVERTED` trong cùng transaction.
- Mỗi booking item có lịch riêng; status/history vẫn áp dụng ở cấp booking header.
- Không hard-delete package/category/consultant đã được booking tham chiếu; ưu tiên `is_active=0`. Giữ snapshot trên item để báo cáo lịch sử.
- `booking_status_history` ghi lần tạo `PENDING` và mọi thay đổi sau đó. Code hiện chỉ cho phép một lần đổi từ `PENDING` sang `CONFIRMED` hoặc `REJECTED`.
- Catalog dịch chuyển từ `messages.properties` sang bảng translation cho nội dung do Admin quản lý; nhãn UI tĩnh vẫn có thể tiếp tục ở message bundle.
- Không lưu password dạng rõ; role `ADMIN` phải được cấp qua provisioning có kiểm soát, không qua đăng ký công khai.

## Mô hình chưa bao gồm

Chưa thêm payment, invoice, refund, availability/slot, review, cart quantity hay reporting snapshot. Báo cáo ban đầu nên là truy vấn/view trên bookings và booking_items.
