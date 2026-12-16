package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.BookingEntity;
import poly.asmjav203.entity.BookingItemEntity;
import poly.asmjav203.entity.BookingStatusHistoryEntity;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.ShoppingCartEntity;
import poly.asmjav203.entity.ShoppingCartItemEntity;
import poly.asmjav203.model.BookingDecisionResult;
import poly.asmjav203.model.BookingDetail;
import poly.asmjav203.model.BookingForm;
import poly.asmjav203.model.BookingRecord;
import poly.asmjav203.model.BookingStatus;
import poly.asmjav203.model.CheckoutForm;
import poly.asmjav203.model.CheckoutItemForm;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationCategory;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.model.ConsultationTimeSlot;
import poly.asmjav203.model.OccupiedSlotsResponse;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.BookingItemRepository;
import poly.asmjav203.repository.BookingRepository;
import poly.asmjav203.repository.BookingRepository.BookingOwnerProjection;
import poly.asmjav203.repository.BookingStatusHistoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.ShoppingCartItemRepository;
import poly.asmjav203.repository.ShoppingCartRepository;

class BookingServiceTest {
    private AccountRepository accountRepository;
    private BookingRepository bookingRepository;
    private BookingItemRepository bookingItemRepository;
    private BookingStatusHistoryRepository historyRepository;
    private ShoppingCartRepository cartRepository;
    private ShoppingCartItemRepository cartItemRepository;
    private PackageRepository packageRepository;
    private ConsultantRepository consultantRepository;
    private NotificationService notificationService;
    private Clock clock;
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        bookingRepository = mock(BookingRepository.class);
        bookingItemRepository = mock(BookingItemRepository.class);
        historyRepository = mock(BookingStatusHistoryRepository.class);
        cartRepository = mock(ShoppingCartRepository.class);
        cartItemRepository = mock(ShoppingCartItemRepository.class);
        packageRepository = mock(PackageRepository.class);
        consultantRepository = mock(ConsultantRepository.class);
        notificationService = mock(NotificationService.class);
        clock = Clock.system(ConsultationTimeSlot.BUSINESS_ZONE);
        bookingService = new BookingService(
                accountRepository,
                bookingRepository,
                bookingItemRepository,
                historyRepository,
                cartRepository,
                cartItemRepository,
                packageRepository,
                consultantRepository,
                notificationService,
                clock);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("TC-ADM-002 — Tải toàn bộ danh sách lịch hẹn khi không chọn bộ lọc trạng thái")
    @Tag("smoke")
    void findAll_nullFilter_queriesAllBookings() {
        when(bookingRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

        assertTrue(bookingService.findAll(null).isEmpty());
        verify(bookingRepository).findAllByOrderByCreatedAtDescIdDesc();
    }

    @Test
    @DisplayName("TC-ADM-002 — Lọc đúng các lịch hẹn đang ở trạng thái Chờ duyệt")
    @Tag("smoke")
    void findAll_withStatusFilter_queriesByStatus() {
        when(bookingRepository.findByStatusOrderByCreatedAtDescIdDesc("PENDING")).thenReturn(List.of());

        assertTrue(bookingService.findAll(BookingStatus.PENDING).isEmpty());
        verify(bookingRepository).findByStatusOrderByCreatedAtDescIdDesc("PENDING");
    }

    @Test
    @DisplayName("TC-ADM-004 — Quản trị viên duyệt thay (khi chuyên viên chưa gắn tài khoản), làm sạch ghi chú và báo sinh viên")
    @Tag("smoke")
    void updateStatus_withNote_recordsTrimmedNoteAndNotifiesStudent() {
        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        admin.setEmail("admin@example.test");
        BookingEntity pendingBooking = pendingBookingWithConsultant(101L, 2, null, LocalDate.of(2026, 12, 20), "09:00–11:00");
        ConsultantEntity unlinkedConsultant = pendingBooking.getItems().get(0).getConsultant();

        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.findWithItemsById(101L)).thenReturn(Optional.of(pendingBooking));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(unlinkedConsultant));
        when(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                        2, LocalDate.of(2026, 12, 20), "09:00–11:00", List.of("CONFIRMED"), 101L))
                .thenReturn(false);
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(pendingBooking);
        BookingOwnerProjection owner = mock(BookingOwnerProjection.class);
        when(owner.getAccountId()).thenReturn(5L);
        when(owner.getItemCount()).thenReturn(2);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.of(owner));

        BookingDecisionResult result = bookingService.updateStatus(
                101L, BookingStatus.CONFIRMED, "  Đã sắp xếp phòng  ", "admin@example.test");

        assertEquals(BookingDecisionResult.UPDATED, result);
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals("Đã sắp xếp phòng", historyCaptor.getValue().getNote());
        assertEquals("CONFIRMED", historyCaptor.getValue().getToStatus());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CONFIRMED"), contains("#101 (2 gói)"), contains("#101 (2 packages)"), eq("/booking/list"));
    }

    @Test
    @DisplayName("TC-ADM-021 — Chặn Quản trị viên tự xác nhận lịch của chuyên viên đã có tài khoản, vẫn cho phép Từ chối sự cố")
    @Tag("regression")
    void updateStatus_linkedConsultant_blocksAdminConfirmAndAllowsReject() {
        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        admin.setEmail("admin@example.test");
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        BookingEntity pendingBooking = pendingBookingWithConsultant(
                101L, 2, consultantAccount, LocalDate.of(2026, 12, 20), "09:00–11:00");

        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.findWithItemsById(101L)).thenReturn(Optional.of(pendingBooking));

        BookingDecisionResult confirmResult = bookingService.updateStatus(
                101L, BookingStatus.CONFIRMED, "Admin confirm", "admin@example.test");

        assertEquals(BookingDecisionResult.CONSULTANT_APPROVAL_REQUIRED, confirmResult);
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
        verify(historyRepository, never()).save(any());

        when(bookingRepository.transitionFromPending(eq(101L), eq("REJECTED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(pendingBooking);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.empty());

        BookingDecisionResult rejectResult = bookingService.updateStatus(
                101L, BookingStatus.REJECTED, "Hủy khẩn cấp", "admin@example.test");
        assertEquals(BookingDecisionResult.UPDATED, rejectResult);
    }

    @Test
    @DisplayName("TC-ADM-004 — Lưu ghi chú rỗng khi người duyệt chỉ nhập toàn khoảng trắng")
    @Tag("regression")
    void updateStatus_blankNote_recordsNullInHistory() {
        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        BookingEntity pendingBooking = pendingBookingWithConsultant(101L, 2, null, LocalDate.of(2026, 12, 20), "09:00–11:00");
        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.findWithItemsById(101L)).thenReturn(Optional.of(pendingBooking));
        when(bookingRepository.transitionFromPending(eq(101L), eq("REJECTED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(pendingBooking);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.empty());

        assertEquals(
                BookingDecisionResult.UPDATED,
                bookingService.updateStatus(101L, BookingStatus.REJECTED, "   ", "admin@example.test"));
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals(null, historyCaptor.getValue().getNote());
    }

    @Test
    @DisplayName("TC-ADM-005 — Chặn ghi chú xử lý lịch hẹn vượt quá 500 ký tự ở tầng nghiệp vụ")
    @Tag("regression")
    void updateStatus_noteTooLong_throwsIllegalArgumentException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "a".repeat(501), "admin@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
    }

    @Test
    @DisplayName("TC-ADM-006 — Chống ghi đè khi hai người cùng duyệt và cấm đưa đơn đã chốt quay lại Chờ duyệt")
    @Tag("regression")
    void updateStatus_pendingOrStale_returnsStaleWithoutHistory() {
        assertEquals(
                BookingDecisionResult.STALE,
                bookingService.updateStatus(101L, BookingStatus.PENDING, "note", "admin@example.test"));

        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        BookingEntity pendingBooking = pendingBookingWithConsultant(101L, 2, null, LocalDate.of(2026, 12, 20), "09:00–11:00");
        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.findWithItemsById(101L)).thenReturn(Optional.of(pendingBooking));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2)))
                .thenReturn(List.of(pendingBooking.getItems().get(0).getConsultant()));
        when(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                        2, LocalDate.of(2026, 12, 20), "09:00–11:00", List.of("CONFIRMED"), 101L))
                .thenReturn(false);
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(0);

        assertEquals(
                BookingDecisionResult.STALE,
                bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "note", "admin@example.test"));
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-ADM-006 — Trả về trạng thái không hợp lệ an toàn nếu không tìm thấy tài khoản người duyệt")
    @Tag("regression")
    void updateStatus_unknownAdmin_returnsStaleInsteadOfThrowing() {
        when(accountRepository.findByEmail("missing@example.test")).thenReturn(Optional.empty());

        assertEquals(
                BookingDecisionResult.STALE,
                bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "note", "missing@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
    }

    @Test
    @DisplayName("TC-ADM-003 — Cộng đúng tổng thời lượng nhiều gói và nạp đầy đủ lịch sử xử lý lịch hẹn")
    @Tag("smoke")
    void findDetailById_found_sumsDurationAndLoadsHistory() {
        BookingEntity booking = new BookingEntity();
        booking.setId(101L);
        booking.setContactName("Nguyễn Văn A");
        booking.setContactEmail("a@example.test");
        booking.setStatus("CONFIRMED");
        booking.setCreatedAt(LocalDateTime.of(2026, 12, 11, 9, 0));
        booking.setUpdatedAt(LocalDateTime.of(2026, 12, 11, 10, 0));

        BookingItemEntity item1 = new BookingItemEntity();
        item1.setId(1L);
        item1.setPackageNameSnapshot("Gói 1");
        item1.setConsultantNameSnapshot("CV 1");
        item1.setPriceSnapshot(BigDecimal.valueOf(300000));
        item1.setDurationSnapshot(45);
        item1.setPreferredDate(LocalDate.of(2026, 12, 20));
        item1.setPreferredTime("09:00–11:00");
        booking.addItem(item1);

        BookingItemEntity item2 = new BookingItemEntity();
        item2.setId(2L);
        item2.setPackageNameSnapshot("Gói 2");
        item2.setConsultantNameSnapshot("CV 2");
        item2.setPriceSnapshot(BigDecimal.valueOf(450000));
        item2.setDurationSnapshot(60);
        item2.setPreferredDate(LocalDate.of(2026, 12, 21));
        item2.setPreferredTime("13:00–15:00");
        booking.addItem(item2);

        AccountEntity actor = new AccountEntity();
        actor.setEmail("admin@example.test");
        actor.setFullName("Admin");
        BookingStatusHistoryEntity history = new BookingStatusHistoryEntity();
        history.setId(2L);
        history.setFromStatus("PENDING");
        history.setToStatus("CONFIRMED");
        history.setChangedBy(actor);
        history.setChangedAt(LocalDateTime.of(2026, 12, 11, 10, 0));
        history.setNote("Đã duyệt");

        when(bookingRepository.findWithItemsById(101L)).thenReturn(Optional.of(booking));
        when(historyRepository.findByBookingIdOrderByChangedAtDescIdDesc(101L)).thenReturn(List.of(history));
        when(bookingRepository.findWithItemsById(999L)).thenReturn(Optional.empty());

        Optional<BookingDetail> detail = bookingService.findDetailById(101L);
        assertTrue(detail.isPresent());
        assertEquals(105, detail.get().getDurationMinutes());
        assertEquals(2, detail.get().getBooking().getItems().size());
        assertEquals(1, detail.get().getHistory().size());
        assertEquals("Đã duyệt", detail.get().getHistory().get(0).getNote());
        assertTrue(bookingService.findDetailById(999L).isEmpty());
    }

    @Test
    @DisplayName("TC-CART-007 — Đặt lịch từ giỏ hàng thành công: khóa an toàn, lưu đơn, đóng giỏ và gửi thông báo")
    @Tag("smoke")
    void createFromCart_locksAccountAndCartAndConvertsCart() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setId(77L);
        cart.setAccount(student);

        CategoryEntity category = new CategoryEntity();
        category.setId(1);
        category.setCode("career");
        category.setActive(true);
        category.upsertTranslation("vi", "Nghề nghiệp", "");

        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setFullName("Nguyễn Minh Anh");
        consultant.setActive(true);
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        consultantAccount.setEmail("consultant@example.test");
        consultant.setAccount(consultantAccount);

        PackageEntity pkg = new PackageEntity();
        pkg.setId(1);
        pkg.setCode("pkg-1");
        pkg.setCategory(category);
        pkg.setConsultant(consultant);
        pkg.setPrice(BigDecimal.valueOf(450000));
        pkg.setDurationMinutes(60);
        pkg.setImageUrl("/images/career.svg");
        pkg.setActive(true);
        pkg.upsertTranslation("vi", "Gói định hướng", "");

        ShoppingCartItemEntity cartItem = new ShoppingCartItemEntity();
        cartItem.setId(11L);
        cartItem.setCart(cart);
        cartItem.setConsultationPackage(pkg);

        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(77L)).thenReturn(List.of(cartItem));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(consultant));
        when(bookingItemRepository.existsOccupiedSlot(
                        eq(2), any(), eq("09:00–11:00"), eq(BookingService.BLOCKING_SLOT_STATUSES)))
                .thenReturn(false);
        when(packageRepository.getReferenceById(1)).thenReturn(pkg);
        when(consultantRepository.getReferenceById(2)).thenReturn(consultant);
        when(consultantRepository.findByIdInAndAccountIsNotNull(any())).thenReturn(List.of(consultant));
        when(bookingRepository.saveAndFlush(any(BookingEntity.class))).thenAnswer(invocation -> {
            BookingEntity b = invocation.getArgument(0);
            b.setId(501L);
            b.setCreatedAt(LocalDateTime.now());
            return b;
        });
        when(cartRepository.markConverted(eq(77L), eq(5L), any())).thenReturn(1);

        CheckoutItemForm item = new CheckoutItemForm();
        item.setCartItemId(11L);
        item.setPreferredDate(LocalDate.now(clock).plusDays(2));
        item.setPreferredTime("09:00–11:00");
        item.setNote("  Tư vấn CV  ");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("  Sinh viên A  ");
        form.setItems(List.of(item));

        List<BookingRecord> records = bookingService.createFromCart(form, "student@example.test");

        assertEquals(1, records.size());
        BookingRecord record = records.get(0);
        assertEquals(501L, record.getId());
        assertEquals("Sinh viên A", record.getFullName());
        assertEquals(1, record.getItems().size());
        assertEquals("Tư vấn CV", record.getItems().get(0).getNote());
        verify(accountRepository).lockByEmail("student@example.test");
        verify(consultantRepository).lockByIdInOrderByIdAsc(List.of(2));
        verify(cartRepository).markConverted(eq(77L), eq(5L), any());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CREATED"), contains("#501"), contains("#501"), eq("/booking/list"));
        verify(notificationService).notifyAccount(
                eq(22L), eq("BOOKING_ASSIGNED"), contains("#501"), contains("#501"), eq("/consultant/schedule/501"));
    }

    @Test
    @DisplayName("TC-BOOK-008 — Chặn chọn trùng khung giờ cho 2 gói cùng chuyên viên ngay trong giỏ và giữ nguyên giỏ")
    @Tag("regression")
    void createFromCart_intraCartDuplicateSlot_throwsConflictAndKeepsCartActive() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setId(77L);
        cart.setAccount(student);

        CategoryEntity category = new CategoryEntity();
        category.setId(1);
        category.setCode("career");
        category.setActive(true);
        category.upsertTranslation("vi", "Nghề nghiệp", "");

        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setFullName("Nguyễn Minh Anh");
        consultant.setActive(true);

        PackageEntity pkg1 = new PackageEntity();
        pkg1.setId(1);
        pkg1.setCode("pkg-1");
        pkg1.setCategory(category);
        pkg1.setConsultant(consultant);
        pkg1.setPrice(BigDecimal.valueOf(300000));
        pkg1.setDurationMinutes(60);
        pkg1.setImageUrl("/images/c.svg");
        pkg1.setActive(true);
        pkg1.upsertTranslation("vi", "Gói 1", "");

        PackageEntity pkg2 = new PackageEntity();
        pkg2.setId(2);
        pkg2.setCode("pkg-2");
        pkg2.setCategory(category);
        pkg2.setConsultant(consultant);
        pkg2.setPrice(BigDecimal.valueOf(400000));
        pkg2.setDurationMinutes(60);
        pkg2.setImageUrl("/images/c.svg");
        pkg2.setActive(true);
        pkg2.upsertTranslation("vi", "Gói 2", "");

        ShoppingCartItemEntity ci1 = new ShoppingCartItemEntity();
        ci1.setId(11L);
        ci1.setCart(cart);
        ci1.setConsultationPackage(pkg1);
        ShoppingCartItemEntity ci2 = new ShoppingCartItemEntity();
        ci2.setId(12L);
        ci2.setCart(cart);
        ci2.setConsultationPackage(pkg2);

        LocalDate day = LocalDate.now(clock).plusDays(2);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(77L)).thenReturn(List.of(ci1, ci2));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(consultant));
        when(bookingItemRepository.existsOccupiedSlot(2, day, "09:00–11:00", BookingService.BLOCKING_SLOT_STATUSES))
                .thenReturn(false);

        CheckoutItemForm s1 = new CheckoutItemForm();
        s1.setCartItemId(11L);
        s1.setPreferredDate(day);
        s1.setPreferredTime("09:00–11:00");
        CheckoutItemForm s2 = new CheckoutItemForm();
        s2.setCartItemId(12L);
        s2.setPreferredDate(day);
        s2.setPreferredTime("09:00–11:00");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("Sinh viên A");
        form.setItems(List.of(s1, s2));

        BookingSlotConflictException ex = assertThrows(
                BookingSlotConflictException.class,
                () -> bookingService.createFromCart(form, "student@example.test"));
        assertEquals(1, ex.getViolations().size());
        assertEquals(1, ex.getViolations().get(0).getItemIndex());
        assertEquals(BookingSlotConflictException.CODE_DUPLICATE_IN_CART, ex.getViolations().get(0).getMessageCode());
        verify(bookingRepository, never()).saveAndFlush(any());
        verify(cartRepository, never()).markConverted(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("TC-BOOK-009 — Hủy toàn bộ lượt đặt từ giỏ và giữ nguyên giỏ nếu có 1 gói trùng lịch hoặc quá giờ")
    @Tag("regression")
    void createFromCart_dbOccupiedSlot_throwsConflictWithItemIndexAndKeepsCartActive() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setId(77L);
        cart.setAccount(student);

        CategoryEntity category = new CategoryEntity();
        category.setId(1);
        category.setCode("career");
        category.setActive(true);
        category.upsertTranslation("vi", "Nghề nghiệp", "");

        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setFullName("Nguyễn Minh Anh");
        consultant.setActive(true);

        PackageEntity pkg = new PackageEntity();
        pkg.setId(1);
        pkg.setCode("pkg-1");
        pkg.setCategory(category);
        pkg.setConsultant(consultant);
        pkg.setPrice(BigDecimal.valueOf(300000));
        pkg.setDurationMinutes(60);
        pkg.setImageUrl("/images/c.svg");
        pkg.setActive(true);
        pkg.upsertTranslation("vi", "Gói 1", "");

        ShoppingCartItemEntity ci = new ShoppingCartItemEntity();
        ci.setId(11L);
        ci.setCart(cart);
        ci.setConsultationPackage(pkg);

        LocalDate day = LocalDate.now(clock).plusDays(2);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(77L)).thenReturn(List.of(ci));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(consultant));
        when(bookingItemRepository.existsOccupiedSlot(2, day, "13:00–15:00", BookingService.BLOCKING_SLOT_STATUSES))
                .thenReturn(true);

        CheckoutItemForm s1 = new CheckoutItemForm();
        s1.setCartItemId(11L);
        s1.setPreferredDate(day);
        s1.setPreferredTime("13:00–15:00");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("Sinh viên A");
        form.setItems(List.of(s1));

        BookingSlotConflictException ex = assertThrows(
                BookingSlotConflictException.class,
                () -> bookingService.createFromCart(form, "student@example.test"));
        assertEquals(0, ex.getViolations().get(0).getItemIndex());
        assertEquals(BookingSlotConflictException.CODE_OCCUPIED, ex.getViolations().get(0).getMessageCode());
        verify(bookingRepository, never()).saveAndFlush(any());
        verify(cartRepository, never()).markConverted(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("TC-BOOK-009 — Đặt nhiều gói khác chuyên viên: khóa theo ID tăng dần chống khóa chéo và tách đơn riêng")
    @Tag("smoke")
    void createFromCart_multipleConsultants_splitsIntoPerConsultantBookingsAndNotifiesEach() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setId(77L);
        cart.setAccount(student);

        CategoryEntity category = new CategoryEntity();
        category.setId(1);
        category.setCode("career");
        category.setActive(true);
        category.upsertTranslation("vi", "Nghề nghiệp", "");

        AccountEntity accA = new AccountEntity();
        accA.setId(21L);
        ConsultantEntity cv5 = new ConsultantEntity();
        cv5.setId(5);
        cv5.setFullName("Chuyên viên 5");
        cv5.setActive(true);
        cv5.setAccount(accA);

        AccountEntity accB = new AccountEntity();
        accB.setId(22L);
        ConsultantEntity cv2 = new ConsultantEntity();
        cv2.setId(2);
        cv2.setFullName("Chuyên viên 2");
        cv2.setActive(true);
        cv2.setAccount(accB);

        PackageEntity pkgA = new PackageEntity();
        pkgA.setId(1);
        pkgA.setCode("pkg-a");
        pkgA.setCategory(category);
        pkgA.setConsultant(cv5);
        pkgA.setPrice(BigDecimal.valueOf(300000));
        pkgA.setDurationMinutes(60);
        pkgA.setImageUrl("/images/c.svg");
        pkgA.setActive(true);
        pkgA.upsertTranslation("vi", "Gói A", "");

        PackageEntity pkgB = new PackageEntity();
        pkgB.setId(2);
        pkgB.setCode("pkg-b");
        pkgB.setCategory(category);
        pkgB.setConsultant(cv2);
        pkgB.setPrice(BigDecimal.valueOf(400000));
        pkgB.setDurationMinutes(60);
        pkgB.setImageUrl("/images/c.svg");
        pkgB.setActive(true);
        pkgB.upsertTranslation("vi", "Gói B", "");

        ShoppingCartItemEntity ci1 = new ShoppingCartItemEntity();
        ci1.setId(11L);
        ci1.setCart(cart);
        ci1.setConsultationPackage(pkgA);
        ShoppingCartItemEntity ci2 = new ShoppingCartItemEntity();
        ci2.setId(12L);
        ci2.setCart(cart);
        ci2.setConsultationPackage(pkgB);

        LocalDate day = LocalDate.now(clock).plusDays(2);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(77L)).thenReturn(List.of(ci1, ci2));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2, 5))).thenReturn(List.of(cv2, cv5));
        when(bookingItemRepository.existsOccupiedSlot(any(), eq(day), any(), eq(BookingService.BLOCKING_SLOT_STATUSES)))
                .thenReturn(false);
        when(packageRepository.getReferenceById(1)).thenReturn(pkgA);
        when(packageRepository.getReferenceById(2)).thenReturn(pkgB);
        when(consultantRepository.getReferenceById(5)).thenReturn(cv5);
        when(consultantRepository.getReferenceById(2)).thenReturn(cv2);
        when(consultantRepository.findByIdInAndAccountIsNotNull(java.util.Set.of(5))).thenReturn(List.of(cv5));
        when(consultantRepository.findByIdInAndAccountIsNotNull(java.util.Set.of(2))).thenReturn(List.of(cv2));
        long[] nextId = {601L};
        when(bookingRepository.saveAndFlush(any(BookingEntity.class))).thenAnswer(invocation -> {
            BookingEntity b = invocation.getArgument(0);
            b.setId(nextId[0]++);
            b.setCreatedAt(LocalDateTime.now());
            return b;
        });
        when(cartRepository.markConverted(eq(77L), eq(5L), any())).thenReturn(1);

        CheckoutItemForm s1 = new CheckoutItemForm();
        s1.setCartItemId(11L);
        s1.setPreferredDate(day);
        s1.setPreferredTime("09:00–11:00");
        CheckoutItemForm s2 = new CheckoutItemForm();
        s2.setCartItemId(12L);
        s2.setPreferredDate(day);
        s2.setPreferredTime("09:00–11:00");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("Sinh viên A");
        form.setItems(List.of(s1, s2));

        List<BookingRecord> created = bookingService.createFromCart(form, "student@example.test");

        assertEquals(2, created.size());
        assertEquals(601L, created.get(0).getId());
        assertEquals(602L, created.get(1).getId());
        verify(consultantRepository).lockByIdInOrderByIdAsc(List.of(2, 5));
        verify(cartRepository).markConverted(eq(77L), eq(5L), any());
        verify(notificationService).notifyAccount(
                eq(21L), eq("BOOKING_ASSIGNED"), contains("#601"), contains("#601"), eq("/consultant/schedule/601"));
        verify(notificationService).notifyAccount(
                eq(22L), eq("BOOKING_ASSIGNED"), contains("#602"), contains("#602"), eq("/consultant/schedule/602"));
    }

    @Test
    @DisplayName("TC-BOOK-002 — Từ chối khung giờ lạ nằm ngoài 3 ca tư vấn cố định khi đặt từ giỏ hàng")
    @Tag("regression")
    void createFromCart_invalidTimeSlot_throwsIllegalArgumentException() {
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        ShoppingCartEntity cart = new ShoppingCartEntity();
        cart.setId(77L);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));

        CheckoutItemForm item = new CheckoutItemForm();
        item.setCartItemId(11L);
        item.setPreferredDate(LocalDate.now().plusDays(1));
        item.setPreferredTime("22:00-23:00");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("Sinh viên A");
        form.setItems(List.of(item));

        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.createFromCart(form, "student@example.test"));
        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-CONS-006 — Chuyên viên xác nhận lịch hẹn được giao, lưu lịch sử và thông báo cho sinh viên")
    @Tag("smoke")
    void updateStatusForConsultant_ownedBooking_updatesRecordsHistoryAndNotifiesStudent() {
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        consultantAccount.setEmail("consultant@example.test");
        BookingEntity pendingBooking = pendingBookingWithConsultant(
                101L, 2, consultantAccount, LocalDate.of(2026, 12, 20), "09:00–11:00");
        ConsultantEntity consultant = pendingBooking.getItems().get(0).getConsultant();

        when(consultantRepository.findByAccountEmail("consultant@example.test")).thenReturn(Optional.of(consultant));
        when(bookingRepository.findWithItemsByIdAndConsultantId(101L, 2)).thenReturn(Optional.of(pendingBooking));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(consultant));
        when(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                        2, LocalDate.of(2026, 12, 20), "09:00–11:00", List.of("CONFIRMED"), 101L))
                .thenReturn(false);
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(pendingBooking);
        BookingOwnerProjection owner = mock(BookingOwnerProjection.class);
        when(owner.getAccountId()).thenReturn(5L);
        when(owner.getItemCount()).thenReturn(1);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.of(owner));

        BookingDecisionResult result = bookingService.updateStatusForConsultant(
                101L, BookingStatus.CONFIRMED, "  Hẹn gặp bạn lúc 9h  ", "consultant@example.test");

        assertEquals(BookingDecisionResult.UPDATED, result);
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals(consultantAccount, historyCaptor.getValue().getChangedBy());
        assertEquals("Hẹn gặp bạn lúc 9h", historyCaptor.getValue().getNote());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CONFIRMED"), contains("#101"), contains("#101"), eq("/booking/list"));
    }

    @Test
    @DisplayName("TC-CONS-009 — Chặn chuyên viên xác nhận trùng khung giờ với một lịch đã xác nhận khác")
    @Tag("regression")
    void updateStatusForConsultant_slotAlreadyConfirmed_returnsSlotConflict() {
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        BookingEntity pendingBooking = pendingBookingWithConsultant(
                101L, 2, consultantAccount, LocalDate.of(2026, 12, 20), "09:00–11:00");
        ConsultantEntity consultant = pendingBooking.getItems().get(0).getConsultant();

        when(consultantRepository.findByAccountEmail("consultant@example.test")).thenReturn(Optional.of(consultant));
        when(bookingRepository.findWithItemsByIdAndConsultantId(101L, 2)).thenReturn(Optional.of(pendingBooking));
        when(consultantRepository.lockByIdInOrderByIdAsc(List.of(2))).thenReturn(List.of(consultant));
        when(bookingItemRepository.existsOccupiedSlotExcludingBooking(
                        2, LocalDate.of(2026, 12, 20), "09:00–11:00", List.of("CONFIRMED"), 101L))
                .thenReturn(true);

        BookingDecisionResult result = bookingService.updateStatusForConsultant(
                101L, BookingStatus.CONFIRMED, "ok", "consultant@example.test");

        assertEquals(BookingDecisionResult.SLOT_CONFLICT, result);
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-CONS-007 — Chặn chuyên viên bấm duyệt hoặc từ chối hộ lịch hẹn của chuyên viên khác")
    @Tag("regression")
    void updateStatusForConsultant_notAssignedToConsultant_returnsStaleWithoutTransition() {
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setAccount(consultantAccount);

        when(consultantRepository.findByAccountEmail("consultant@example.test")).thenReturn(Optional.of(consultant));
        when(bookingRepository.findWithItemsByIdAndConsultantId(202L, 2)).thenReturn(Optional.empty());

        assertEquals(
                BookingDecisionResult.STALE,
                bookingService.updateStatusForConsultant(
                        202L, BookingStatus.CONFIRMED, "ok", "consultant@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("TC-CONS-003 — Trả danh sách trống và 0 đơn chờ an toàn khi tài khoản chưa gắn hồ sơ chuyên viên")
    @Tag("regression")
    void consultantScheduleQueries_unlinkedAccount_returnEmptyAndZero() {
        when(consultantRepository.findByAccountEmail("unlinked@example.test")).thenReturn(Optional.empty());

        assertTrue(bookingService.findForConsultant("unlinked@example.test", BookingStatus.PENDING, null).isEmpty());
        assertEquals(0L, bookingService.countPendingForConsultant("unlinked@example.test"));
        assertTrue(bookingService.findDetailForConsultant(101L, "unlinked@example.test").isEmpty());
    }

    @Test
    @DisplayName("TC-BOOK-006 — Chặn đặt trực tiếp vào khung giờ chuyên viên đã có người đặt")
    @Tag("regression")
    void create_occupiedSlot_throwsBookingSlotConflictException() {
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ConsultantEntity consultantEntity = new ConsultantEntity();
        consultantEntity.setId(2);

        when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(consultantRepository.lockById(2)).thenReturn(Optional.of(consultantEntity));
        LocalDate futureDay = LocalDate.now(clock).plusDays(2);
        when(bookingItemRepository.existsOccupiedSlot(
                        2, futureDay, "09:00–11:00", BookingService.BLOCKING_SLOT_STATUSES))
                .thenReturn(true);

        BookingForm form = new BookingForm();
        form.setFullName("Sinh viên A");
        form.setPreferredDate(futureDay);
        form.setPreferredTime("09:00–11:00");
        Consultant consultant = new Consultant(2, "Nguyễn Minh Anh", "Hướng nghiệp", "Bio");
        ConsultationPackage pkg = new ConsultationPackage(
                1,
                "Gói 1",
                "Mô tả",
                new ConsultationCategory(1, "Nghề nghiệp", "Mô tả"),
                consultant,
                BigDecimal.valueOf(300000),
                60,
                true,
                "/images/c.svg",
                false,
                0);

        BookingSlotConflictException ex = assertThrows(
                BookingSlotConflictException.class,
                () -> bookingService.create(form, pkg, consultant, "student@example.test"));
        assertEquals("booking.time.occupied", ex.getViolations().get(0).getMessageCode());
        verify(consultantRepository).lockById(2);
        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-BOOK-005 — Chặn đặt trực tiếp cho khung giờ hôm nay đã bắt đầu hoặc đi qua (giờ Việt Nam)")
    @Tag("regression")
    void create_pastSlotToday_throwsBookingSlotConflictException() {
        Clock fixedClock = Clock.fixed(
                LocalDateTime.of(2026, 12, 15, 9, 5, 0)
                        .atZone(ConsultationTimeSlot.BUSINESS_ZONE)
                        .toInstant(),
                ConsultationTimeSlot.BUSINESS_ZONE);
        BookingService fixedService = new BookingService(
                accountRepository,
                bookingRepository,
                bookingItemRepository,
                historyRepository,
                cartRepository,
                cartItemRepository,
                packageRepository,
                consultantRepository,
                notificationService,
                fixedClock);

        AccountEntity student = new AccountEntity();
        student.setId(5L);
        when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(student));

        BookingForm form = new BookingForm();
        form.setFullName("Sinh viên A");
        form.setPreferredDate(LocalDate.of(2026, 12, 15));
        form.setPreferredTime("09:00–11:00");
        Consultant consultant = new Consultant(2, "Nguyễn Minh Anh", "Hướng nghiệp", "Bio");
        ConsultationPackage pkg = new ConsultationPackage(
                1,
                "Gói 1",
                "Mô tả",
                new ConsultationCategory(1, "Nghề nghiệp", "Mô tả"),
                consultant,
                BigDecimal.valueOf(300000),
                60,
                true,
                "/images/c.svg",
                false,
                0);

        BookingSlotConflictException ex = assertThrows(
                BookingSlotConflictException.class,
                () -> fixedService.create(form, pkg, consultant, "student@example.test"));
        assertEquals("booking.time.past", ex.getViolations().get(0).getMessageCode());
        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("TC-BOOK-007 — Tự động mở lại khung giờ để đặt mới ngay sau khi lịch cũ bị Từ chối")
    @Tag("smoke")
    void create_freeSlot_locksConsultantAndPersistsBooking() {
        AccountEntity student = new AccountEntity();
        student.setId(5L);
        student.setEmail("student@example.test");
        ConsultantEntity consultantEntity = new ConsultantEntity();
        consultantEntity.setId(2);
        PackageEntity pkgEntity = new PackageEntity();
        pkgEntity.setId(1);

        LocalDate futureDay = LocalDate.now(clock).plusDays(2);
        when(accountRepository.findByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(consultantRepository.lockById(2)).thenReturn(Optional.of(consultantEntity));
        when(bookingItemRepository.existsOccupiedSlot(
                        2, futureDay, "13:00–15:00", BookingService.BLOCKING_SLOT_STATUSES))
                .thenReturn(false);
        when(packageRepository.getReferenceById(1)).thenReturn(pkgEntity);
        when(consultantRepository.getReferenceById(2)).thenReturn(consultantEntity);
        when(consultantRepository.findByIdInAndAccountIsNotNull(any())).thenReturn(List.of());
        when(bookingRepository.saveAndFlush(any(BookingEntity.class))).thenAnswer(invocation -> {
            BookingEntity b = invocation.getArgument(0);
            b.setId(701L);
            b.setCreatedAt(LocalDateTime.now());
            return b;
        });

        BookingForm form = new BookingForm();
        form.setFullName("Sinh viên A");
        form.setPreferredDate(futureDay);
        form.setPreferredTime("13:00–15:00");
        Consultant consultant = new Consultant(2, "Nguyễn Minh Anh", "Hướng nghiệp", "Bio");
        ConsultationPackage pkg = new ConsultationPackage(
                1,
                "Gói 1",
                "Mô tả",
                new ConsultationCategory(1, "Nghề nghiệp", "Mô tả"),
                consultant,
                BigDecimal.valueOf(300000),
                60,
                true,
                "/images/c.svg",
                false,
                0);

        BookingRecord created = bookingService.create(form, pkg, consultant, "student@example.test");
        assertEquals(701L, created.getId());
        verify(consultantRepository).lockById(2);
    }

    @Test
    @DisplayName("TC-BOOK-010 — Tổng hợp danh sách khung giờ đã kín và khung giờ đã qua hôm nay để làm mờ trên giao diện")
    @Tag("smoke")
    void findUnavailableTimeSlots_combinesDbOccupiedAndPastToday() {
        Clock fixedClock = Clock.fixed(
                LocalDateTime.of(2026, 12, 15, 10, 0, 0)
                        .atZone(ConsultationTimeSlot.BUSINESS_ZONE)
                        .toInstant(),
                ConsultationTimeSlot.BUSINESS_ZONE);
        BookingService fixedService = new BookingService(
                accountRepository,
                bookingRepository,
                bookingItemRepository,
                historyRepository,
                cartRepository,
                cartItemRepository,
                packageRepository,
                consultantRepository,
                notificationService,
                fixedClock);

        LocalDate today = LocalDate.of(2026, 12, 15);
        when(bookingItemRepository.findOccupiedTimes(2, today, BookingService.BLOCKING_SLOT_STATUSES))
                .thenReturn(List.of("13:00–15:00"));

        OccupiedSlotsResponse response = fixedService.findUnavailableTimeSlots(2, today);
        assertEquals(List.of("13:00–15:00"), response.occupied());
        assertEquals(List.of("09:00–11:00"), response.past());
        assertEquals(List.of("09:00–11:00", "13:00–15:00"), response.unavailable());
    }

    private static BookingEntity pendingBookingWithConsultant(
            long bookingId, int consultantId, AccountEntity consultantAccount, LocalDate date, String time) {
        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(consultantId);
        consultant.setFullName("Chuyên viên " + consultantId);
        consultant.setAccount(consultantAccount);

        BookingEntity booking = new BookingEntity();
        booking.setId(bookingId);
        booking.setStatus("PENDING");
        booking.setContactName("Sinh viên");
        booking.setContactEmail("student@example.test");

        BookingItemEntity item = new BookingItemEntity();
        item.setId(1L);
        item.setConsultant(consultant);
        item.setPackageNameSnapshot("Gói 1");
        item.setConsultantNameSnapshot(consultant.getFullName());
        item.setPriceSnapshot(BigDecimal.valueOf(300000));
        item.setDurationSnapshot(60);
        item.setPreferredDate(date);
        item.setPreferredTime(time);
        booking.addItem(item);
        return booking;
    }
}
