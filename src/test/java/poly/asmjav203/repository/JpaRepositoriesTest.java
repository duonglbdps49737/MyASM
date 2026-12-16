package poly.asmjav203.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.BookingEntity;
import poly.asmjav203.entity.BookingItemEntity;
import poly.asmjav203.entity.BookingStatusHistoryEntity;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.NotificationEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.PasswordResetTokenEntity;
import poly.asmjav203.entity.PermissionEntity;
import poly.asmjav203.entity.RoleEntity;
import poly.asmjav203.entity.ShoppingCartEntity;
import poly.asmjav203.entity.ShoppingCartItemEntity;
import poly.asmjav203.repository.BookingItemRepository.CategoryRevenueProjection;
import poly.asmjav203.repository.BookingItemRepository.ConsultantReportProjection;
import poly.asmjav203.repository.BookingItemRepository.PackageBookingCount;
import poly.asmjav203.repository.BookingItemRepository.TopCustomerProjection;
import poly.asmjav203.support.Texts;

/**
 * End-to-end Hibernate + Spring Data JPA verification of entity mappings, Derived Query Methods,
 * JPQL @Query, Pageable/Sort, GROUP BY Projections, @Modifying updates, and pessimistic locks.
 */
@DataJpaTest
@ActiveProfiles("test")
class JpaRepositoriesTest {
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private CategoryRepository categoryRepository;
    @Autowired
    private ConsultantRepository consultantRepository;
    @Autowired
    private PackageRepository packageRepository;
    @Autowired
    private ShoppingCartRepository cartRepository;
    @Autowired
    private ShoppingCartItemRepository cartItemRepository;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private BookingItemRepository bookingItemRepository;
    @Autowired
    private BookingStatusHistoryRepository historyRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired
    private jakarta.persistence.EntityManager entityManager;

    @Test
    @DisplayName("TC-DATA-001 — Truy vấn tài khoản kèm đầy đủ vai trò, quyền hạn, tìm kiếm và khóa dữ liệu an toàn")
    @Tag("smoke")
    void accountAndRoleRepositories_verifyMappingsAndQueries() {
        PermissionEntity perm = new PermissionEntity();
        perm.setCode("booking.read.all");
        perm.setName("Read all bookings");
        entityManager.persist(perm);

        RoleEntity adminRole = new RoleEntity();
        adminRole.setCode("ADMIN");
        adminRole.setName("Quản trị viên");
        adminRole.getPermissions().add(perm);
        roleRepository.save(adminRole);

        AccountEntity account = new AccountEntity();
        account.setEmail("admin_test@example.test");
        account.setFullName("Quản trị viên");
        account.setPasswordHash("$2a$12$hash");
        account.getRoles().add(adminRole);
        accountRepository.saveAndFlush(account);
        entityManager.clear();

        Optional<AccountEntity> loaded =
                accountRepository.findWithRolesAndPermissionsByEmail("admin_test@example.test");
        assertTrue(loaded.isPresent());
        assertEquals(1, loaded.get().getRoles().size());
        assertEquals(1, loaded.get().getRoles().iterator().next().getPermissions().size());

        assertEquals(1, accountRepository.countByRoleCode("ADMIN"));
        assertEquals(1, accountRepository.searchWithRoles(Texts.containsPattern("admin_test")).size());
        assertTrue(accountRepository.lockByEmail("admin_test@example.test").isPresent());
    }

    @Test
    @DisplayName("TC-DATA-002 — Truy vấn gói tư vấn đang mở bán hỗ trợ tìm kiếm song ngữ, phân trang và sắp xếp")
    @Tag("smoke")
    void packageRepository_supportsSearchSortPaginationAndTranslations() {
        CategoryEntity career = persistCategory("career", true, "Định hướng", "Career");
        CategoryEntity inactiveCat = persistCategory("archived", false, "Đã ẩn", "Archived");
        ConsultantEntity consultant = persistConsultant("con-1", "Nguyễn Minh Anh", true, "Nghề nghiệp", "Career");

        PackageEntity p1 = persistPackage("pkg-1", career, consultant, new BigDecimal("450000"), true, true,
                "Khám phá thế mạnh", "Discover strengths");
        PackageEntity p2 = persistPackage("pkg-2", career, consultant, new BigDecimal("300000"), true, false,
                "Chuẩn bị CV", "Prepare CV");
        persistPackage("pkg-hidden", inactiveCat, consultant, new BigDecimal("200000"), true, true,
                "Gói ẩn", "Hidden package");
        entityManager.flush();
        entityManager.clear();

        assertEquals(2, packageRepository.countByActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue());
        assertEquals(1, packageRepository
                .findByFeaturedTrueAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc().size());
        assertEquals(1, packageRepository
                .findByPriceBetweenAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrueOrderByIdAsc(
                        new BigDecimal("400000"), new BigDecimal("500000"))
                .size());

        Page<PackageEntity> page = packageRepository.searchBookable(
                "en", career.getId(), new BigDecimal("250000"), new BigDecimal("500000"),
                Texts.containsPattern("cv"), PageRequest.of(0, 6, Sort.by(Sort.Direction.ASC, "price")));
        assertEquals(1, page.getTotalElements());
        assertEquals(p2.getId(), page.getContent().get(0).getId());

        List<PackageEntity> related = packageRepository.findRelatedBookable(p1.getId(), career.getId(), PageRequest.of(0, 3));
        assertEquals(1, related.size());
        assertEquals(p2.getId(), related.get(0).getId());
    }

    @Test
    @DisplayName("TC-DATA-003 — Xác minh cập nhật trạng thái an toàn 1 lần cho Giỏ hàng, Lịch hẹn, Thông báo và dọn mã khôi phục")
    @Tag("smoke")
    void bookingCartAndNotificationRepositories_verifyTransactionsAndProjections() {
        AccountEntity student = new AccountEntity();
        student.setEmail("student@example.test");
        student.setFullName("Sinh viên A");
        student.setPasswordHash("hash");
        accountRepository.saveAndFlush(student);

        CategoryEntity career = persistCategory("career-b", true, "Nghề nghiệp", "Career");
        ConsultantEntity consultant = persistConsultant("con-b", "Trần Quốc Bảo", true, "Học tập", "Study");
        PackageEntity pkg = persistPackage("pkg-b", career, consultant, new BigDecimal("350000"), true, true,
                "Lập kế hoạch", "Plan study");

        // Cart
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setAccount(student);
        cart.setStatus(ShoppingCartEntity.STATUS_ACTIVE);
        cartRepository.saveAndFlush(cart);

        ShoppingCartItemEntity cartItem = new ShoppingCartItemEntity();
        cartItem.setCart(cart);
        cartItem.setConsultationPackage(pkg);
        cartItemRepository.saveAndFlush(cartItem);

        assertTrue(cartItemRepository.existsByCartIdAndConsultationPackageId(cart.getId(), pkg.getId()));
        assertEquals(1, cartRepository.markConverted(cart.getId(), student.getId(), LocalDateTime.now(ZoneOffset.UTC)));
        assertEquals(0, cartRepository.markConverted(cart.getId(), student.getId(), LocalDateTime.now(ZoneOffset.UTC)));

        // Booking + Items + History + Projection
        BookingEntity booking = new BookingEntity();
        booking.setAccount(student);
        booking.setContactName("Sinh viên A");
        booking.setContactEmail("student@example.test");
        booking.setStatus("PENDING");

        BookingItemEntity item = new BookingItemEntity();
        item.setConsultationPackage(pkg);
        item.setConsultant(consultant);
        item.setPackageNameSnapshot("Lập kế hoạch");
        item.setConsultantNameSnapshot("Trần Quốc Bảo");
        item.setPriceSnapshot(new BigDecimal("350000"));
        item.setDurationSnapshot(45);
        item.setPreferredDate(LocalDate.of(2026, 12, 20));
        item.setPreferredTime("09:00–11:00");
        booking.addItem(item);

        BookingStatusHistoryEntity history = new BookingStatusHistoryEntity();
        history.setBooking(booking);
        history.setChangedBy(student);
        history.setToStatus("PENDING");
        booking.getStatusHistory().add(history);

        bookingRepository.saveAndFlush(booking);
        entityManager.clear();

        List<PackageBookingCount> counts = bookingItemRepository.countActiveBookingsByPackage();
        assertEquals(1, counts.size());
        assertEquals(pkg.getId(), counts.get(0).getPackageId());
        assertEquals(1L, counts.get(0).getBookingCount());

        assertEquals(1, bookingRepository.transitionFromPending(booking.getId(), "CONFIRMED", LocalDateTime.now(ZoneOffset.UTC)));
        assertEquals(0, bookingRepository.transitionFromPending(booking.getId(), "REJECTED", LocalDateTime.now(ZoneOffset.UTC)));
        assertEquals(1, historyRepository.findByBookingIdOrderByChangedAtDescIdDesc(booking.getId()).size());

        // Notifications
        NotificationEntity notification = new NotificationEntity();
        notification.setAccount(accountRepository.getReferenceById(student.getId()));
        notification.setType("BOOKING_CREATED");
        notification.setTitleVi("Đã tạo");
        notification.setTitleEn("Created");
        notification.setTargetUrl("/booking/list");
        notification.setRead(false);
        notificationRepository.saveAndFlush(notification);

        assertEquals(1L, notificationRepository.countByAccountEmailAndReadFalse("student@example.test"));
        assertEquals(1, notificationRepository.markRead(notification.getId()));
        assertEquals(0L, notificationRepository.countByAccountEmailAndReadFalse("student@example.test"));
        assertFalse(notificationRepository.findByAccountEmailOrderByCreatedAtDescIdDesc("student@example.test", PageRequest.of(0, 15)).isEmpty());

        // Password reset tokens
        PasswordResetTokenEntity resetToken = new PasswordResetTokenEntity();
        resetToken.setAccount(accountRepository.getReferenceById(student.getId()));
        resetToken.setTokenHash("a".repeat(64));
        resetToken.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        passwordResetTokenRepository.saveAndFlush(resetToken);
        assertTrue(passwordResetTokenRepository.findByTokenHash("a".repeat(64)).isPresent());
        assertEquals(1, passwordResetTokenRepository.purgeExpiredOrUsed(LocalDateTime.now(ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("TC-DATA-004 — Xác minh liên kết tài khoản Chuyên viên và truy vấn lọc riêng lịch từng chuyên viên")
    @Tag("smoke")
    void consultantAccountLinkAndScheduleQueries_verifyMappingAndFilters() {
        AccountEntity student = new AccountEntity();
        student.setEmail("student-sched@example.test");
        student.setFullName("Sinh viên Lịch");
        student.setPasswordHash("hash");
        accountRepository.saveAndFlush(student);

        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setEmail("cv-minhanh@example.test");
        consultantAccount.setFullName("Nguyễn Minh Anh");
        consultantAccount.setPasswordHash("hash");
        accountRepository.saveAndFlush(consultantAccount);

        CategoryEntity cat = persistCategory("career-sched", true, "Nghề nghiệp", "Career");
        ConsultantEntity cv1 = persistConsultant("con-sched-1", "Nguyễn Minh Anh", true, "Hướng nghiệp", "Career");
        cv1.setAccount(consultantAccount);
        consultantRepository.saveAndFlush(cv1);
        ConsultantEntity cv2 = persistConsultant("con-sched-2", "Trần Quốc Bảo", true, "Học tập", "Study");

        PackageEntity pkg1 = persistPackage("pkg-sched-1", cat, cv1, new BigDecimal("400000"), true, false, "Gói 1", "Pkg 1");
        PackageEntity pkg2 = persistPackage("pkg-sched-2", cat, cv2, new BigDecimal("350000"), true, false, "Gói 2", "Pkg 2");

        LocalDate targetDate = LocalDate.of(2026, 12, 22);
        LocalDate otherDate = LocalDate.of(2026, 12, 25);

        BookingEntity b1 = persistBooking(student, pkg1, cv1, "PENDING", targetDate);
        BookingEntity b2 = persistBooking(student, pkg1, cv1, "CONFIRMED", otherDate);
        BookingEntity b3 = persistBooking(student, pkg2, cv2, "PENDING", targetDate);
        entityManager.flush();
        entityManager.clear();

        assertTrue(consultantRepository.findByAccountEmail("cv-minhanh@example.test").isPresent());
        assertTrue(consultantRepository.existsByAccountId(consultantAccount.getId()));
        assertFalse(consultantRepository.existsByAccountIdAndIdNot(consultantAccount.getId(), cv1.getId()));
        assertTrue(consultantRepository.existsByAccountIdAndIdNot(consultantAccount.getId(), cv2.getId()));
        assertEquals(1, consultantRepository.findByIdInAndAccountIsNotNull(List.of(cv1.getId(), cv2.getId())).size());

        assertEquals(2, bookingRepository.findByConsultantSchedule(cv1.getId(), null, null).size());
        assertEquals(1, bookingRepository.findByConsultantSchedule(cv1.getId(), "PENDING", null).size());
        assertEquals(1, bookingRepository.findByConsultantSchedule(cv1.getId(), null, targetDate).size());
        assertEquals(1, bookingRepository.findByConsultantSchedule(cv1.getId(), "CONFIRMED", otherDate).size());
        assertEquals(0, bookingRepository.findByConsultantSchedule(cv1.getId(), "PENDING", otherDate).size());

        assertEquals(1L, bookingRepository.countPendingByConsultantId(cv1.getId()));
        assertTrue(bookingRepository.existsByIdAndConsultantId(b1.getId(), cv1.getId()));
        assertFalse(bookingRepository.existsByIdAndConsultantId(b3.getId(), cv1.getId()));
        assertTrue(bookingRepository.findWithItemsByIdAndConsultantId(b2.getId(), cv1.getId()).isPresent());
        assertTrue(bookingRepository.findWithItemsByIdAndConsultantId(b3.getId(), cv1.getId()).isEmpty());
    }

    @Test
    @DisplayName("TC-REP-002 — Thống kê tổng hợp doanh thu theo danh mục, Top 10 khách hàng và hiệu suất chuyên viên")
    @Tag("smoke")
    void bookingItemRepository_reportProjections_computeAggregatesAndFilters() {
        AccountEntity customer1 = new AccountEntity();
        customer1.setEmail("vip1@example.test");
        customer1.setFullName("Khách VIP 1");
        customer1.setPasswordHash("hash");
        accountRepository.saveAndFlush(customer1);

        AccountEntity customer2 = new AccountEntity();
        customer2.setEmail("vip2@example.test");
        customer2.setFullName("Khách VIP 2");
        customer2.setPasswordHash("hash");
        accountRepository.saveAndFlush(customer2);

        CategoryEntity career = persistCategory("rep-career", true, "Nghề nghiệp", "Career");
        CategoryEntity study = persistCategory("rep-study", true, "Học tập", "Study");
        ConsultantEntity cv1 = persistConsultant("rep-cv-1", "Nguyễn Minh Anh", true, "Hướng nghiệp", "Career");
        ConsultantEntity cv2 = persistConsultant("rep-cv-2", "Trần Quốc Bảo", true, "Học tập", "Study");

        PackageEntity pkgHigh = persistPackage("rep-p1", career, cv1, new BigDecimal("500000"), true, true, "Gói A", "Pkg A");
        PackageEntity pkgLow = persistPackage("rep-p2", career, cv1, new BigDecimal("300000"), true, false, "Gói B", "Pkg B");
        PackageEntity pkgStudy = persistPackage("rep-p3", study, cv2, new BigDecimal("400000"), true, false, "Gói C", "Pkg C");

        persistBooking(customer1, pkgHigh, cv1, "CONFIRMED", LocalDate.of(2026, 12, 20));
        persistBooking(customer1, pkgLow, cv1, "PENDING", LocalDate.of(2026, 12, 21));
        persistBooking(customer2, pkgStudy, cv2, "CONFIRMED", LocalDate.of(2026, 12, 22));
        persistBooking(customer2, pkgStudy, cv2, "REJECTED", LocalDate.of(2026, 12, 23));
        entityManager.flush();
        entityManager.clear();

        List<String> activeStatuses = List.of("PENDING", "CONFIRMED");
        List<CategoryRevenueProjection> byCategory =
                bookingItemRepository.summarizeRevenueByCategory(activeStatuses, null, null);
        assertEquals(2, byCategory.size());
        assertEquals("rep-career", byCategory.get(0).getCategoryCode());
        assertEquals(2L, byCategory.get(0).getBookingCount());
        assertEquals(0, new BigDecimal("800000").compareTo(byCategory.get(0).getTotalRevenue()));
        assertEquals(0, new BigDecimal("500000").compareTo(byCategory.get(0).getMaxPrice()));
        assertEquals(0, new BigDecimal("300000").compareTo(byCategory.get(0).getMinPrice()));
        assertEquals(400000.0, byCategory.get(0).getAvgPrice(), 0.01);

        List<TopCustomerProjection> topCustomers =
                bookingItemRepository.findTopCustomers(activeStatuses, null, null, PageRequest.of(0, 10));
        assertEquals(2, topCustomers.size());
        assertEquals("vip1@example.test", topCustomers.get(0).getEmail());
        assertEquals(2L, topCustomers.get(0).getBookingCount());
        assertEquals(0, new BigDecimal("800000").compareTo(topCustomers.get(0).getTotalSpent()));

        List<ConsultantReportProjection> byConsultant =
                bookingItemRepository.summarizeByConsultant(List.of("CONFIRMED"), null, null);
        assertEquals(2, byConsultant.size());
        assertEquals("rep-cv-1", byConsultant.get(0).getConsultantCode());
        assertEquals(1L, byConsultant.get(0).getSessionCount());
        assertEquals(0, new BigDecimal("500000").compareTo(byConsultant.get(0).getTotalRevenue()));

        // Future date filter excludes current bookings cleanly
        LocalDateTime farFuture = LocalDateTime.of(2099, 1, 1, 0, 0);
        assertTrue(bookingItemRepository.summarizeRevenueByCategory(activeStatuses, farFuture, null).isEmpty());
    }

    @Test
    @DisplayName("TC-DATA-006 — Xác minh truy vấn kiểm tra trùng khung giờ, danh sách ca bận và khóa chuyên viên theo ID tăng dần (V008)")
    void bookingSlotConflictQueries_andConsultantLocks_workAsExpected() {
        AccountEntity student = new AccountEntity();
        student.setEmail("slot-student@example.test");
        student.setFullName("Sinh viên Slot");
        student.setPasswordHash("hash");
        accountRepository.saveAndFlush(student);

        CategoryEntity category = persistCategory("slot-cat", true, "Hướng nghiệp", "Career");
        ConsultantEntity cv1 = persistConsultant("slot-cv-1", "Chuyên viên 1", true, "CV", "CV");
        ConsultantEntity cv2 = persistConsultant("slot-cv-2", "Chuyên viên 2", true, "IT", "IT");
        PackageEntity pkg1 = persistPackage("slot-p1", category, cv1, new BigDecimal("300000"), true, false, "Gói 1", "Pkg 1");
        PackageEntity pkg2 = persistPackage("slot-p2", category, cv2, new BigDecimal("300000"), true, false, "Gói 2", "Pkg 2");

        LocalDate day = LocalDate.of(2026, 12, 25);
        BookingEntity pending = persistBooking(student, pkg1, cv1, "PENDING", day);
        BookingEntity rejected = persistBooking(student, pkg2, cv2, "REJECTED", day);
        entityManager.flush();
        entityManager.clear();

        List<String> blocking = List.of("PENDING", "CONFIRMED");
        assertTrue(bookingItemRepository.existsOccupiedSlot(cv1.getId(), day, "09:00–11:00", blocking));
        assertFalse(bookingItemRepository.existsOccupiedSlot(cv1.getId(), day, "13:00–15:00", blocking));
        assertFalse(bookingItemRepository.existsOccupiedSlot(cv2.getId(), day, "09:00–11:00", blocking));
        assertFalse(bookingItemRepository.existsOccupiedSlot(cv1.getId(), day.plusDays(1), "09:00–11:00", blocking));
        assertFalse(bookingItemRepository.existsOccupiedSlot(cv1.getId(), day, "09:00–11:00", List.of("CONFIRMED")));

        assertFalse(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                cv1.getId(), day, "09:00–11:00", blocking, pending.getId()));
        assertTrue(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                cv1.getId(), day, "09:00–11:00", blocking, rejected.getId()));

        assertTrue(consultantRepository.lockById(cv1.getId()).isPresent());
        List<ConsultantEntity> locked = consultantRepository.lockByIdInOrderByIdAsc(List.of(cv2.getId(), cv1.getId()));
        assertEquals(2, locked.size());
        assertTrue(locked.get(0).getId() < locked.get(1).getId());

        assertEquals(
                List.of("09:00–11:00"),
                bookingItemRepository.findOccupiedTimes(cv1.getId(), day, blocking));
        assertTrue(bookingItemRepository.findOccupiedTimes(cv2.getId(), day, blocking).isEmpty());
    }

    private BookingEntity persistBooking(
            AccountEntity student, PackageEntity pkg, ConsultantEntity consultant, String status, LocalDate date) {
        BookingEntity booking = new BookingEntity();
        booking.setAccount(student);
        booking.setContactName(student.getFullName());
        booking.setContactEmail(student.getEmail());
        booking.setStatus(status);

        BookingItemEntity item = new BookingItemEntity();
        item.setConsultationPackage(pkg);
        item.setConsultant(consultant);
        item.setPackageNameSnapshot(pkg.getCode());
        item.setConsultantNameSnapshot(consultant.getFullName());
        item.setPriceSnapshot(pkg.getPrice());
        item.setDurationSnapshot(pkg.getDurationMinutes());
        item.setPreferredDate(date);
        item.setPreferredTime("09:00–11:00");
        booking.addItem(item);
        return bookingRepository.saveAndFlush(booking);
    }

    private CategoryEntity persistCategory(String code, boolean active, String nameVi, String nameEn) {
        CategoryEntity category = new CategoryEntity();
        category.setCode(code);
        category.setActive(active);
        category = categoryRepository.saveAndFlush(category);
        category.upsertTranslation("vi", nameVi, "Mô tả VI");
        category.upsertTranslation("en", nameEn, "Desc EN");
        return categoryRepository.saveAndFlush(category);
    }

    private ConsultantEntity persistConsultant(String code, String name, boolean active, String specVi, String specEn) {
        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setCode(code);
        consultant.setFullName(name);
        consultant.setActive(active);
        consultant = consultantRepository.saveAndFlush(consultant);
        consultant.upsertTranslation("vi", specVi, "Giới thiệu VI");
        consultant.upsertTranslation("en", specEn, "Intro EN");
        return consultantRepository.saveAndFlush(consultant);
    }

    private PackageEntity persistPackage(
            String code, CategoryEntity category, ConsultantEntity consultant,
            BigDecimal price, boolean active, boolean featured, String nameVi, String nameEn) {
        PackageEntity pkg = new PackageEntity();
        pkg.setCode(code);
        pkg.setCategory(category);
        pkg.setConsultant(consultant);
        pkg.setPrice(price);
        pkg.setDurationMinutes(60);
        pkg.setImageUrl("/images/career.svg");
        pkg.setActive(active);
        pkg.setFeatured(featured);
        pkg = packageRepository.saveAndFlush(pkg);
        pkg.upsertTranslation("vi", nameVi, "Mô tả gói VI");
        pkg.upsertTranslation("en", nameEn, "Package desc EN");
        return packageRepository.saveAndFlush(pkg);
    }
}
