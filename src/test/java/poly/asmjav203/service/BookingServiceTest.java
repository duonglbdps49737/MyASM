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
import poly.asmjav203.model.BookingDetail;
import poly.asmjav203.model.BookingRecord;
import poly.asmjav203.model.BookingStatus;
import poly.asmjav203.model.CheckoutForm;
import poly.asmjav203.model.CheckoutItemForm;
import poly.asmjav203.repository.AccountRepository;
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
    private BookingStatusHistoryRepository historyRepository;
    private ShoppingCartRepository cartRepository;
    private ShoppingCartItemRepository cartItemRepository;
    private PackageRepository packageRepository;
    private ConsultantRepository consultantRepository;
    private NotificationService notificationService;
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        bookingRepository = mock(BookingRepository.class);
        historyRepository = mock(BookingStatusHistoryRepository.class);
        cartRepository = mock(ShoppingCartRepository.class);
        cartItemRepository = mock(ShoppingCartItemRepository.class);
        packageRepository = mock(PackageRepository.class);
        consultantRepository = mock(ConsultantRepository.class);
        notificationService = mock(NotificationService.class);
        bookingService = new BookingService(
                accountRepository,
                bookingRepository,
                historyRepository,
                cartRepository,
                cartItemRepository,
                packageRepository,
                consultantRepository,
                notificationService);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("findAll(null) truy vấn toàn bộ booking không lọc status")
    @Tag("smoke")
    void findAll_nullFilter_queriesAllBookings() {
        when(bookingRepository.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(List.of());

        assertTrue(bookingService.findAll(null).isEmpty());
        verify(bookingRepository).findAllByOrderByCreatedAtDescIdDesc();
    }

    @Test
    @DisplayName("findAll(PENDING) lọc theo status = PENDING")
    @Tag("smoke")
    void findAll_withStatusFilter_queriesByStatus() {
        when(bookingRepository.findByStatusOrderByCreatedAtDescIdDesc("PENDING")).thenReturn(List.of());

        assertTrue(bookingService.findAll(BookingStatus.PENDING).isEmpty());
        verify(bookingRepository).findByStatusOrderByCreatedAtDescIdDesc("PENDING");
    }

    @Test
    @DisplayName("updateStatus lưu note đã trim vào booking_status_history và gửi thông báo cho sinh viên")
    @Tag("smoke")
    void updateStatus_withNote_recordsTrimmedNoteAndNotifiesStudent() {
        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        admin.setEmail("admin@example.test");
        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(new BookingEntity());
        BookingOwnerProjection owner = mock(BookingOwnerProjection.class);
        when(owner.getAccountId()).thenReturn(5L);
        when(owner.getItemCount()).thenReturn(2);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.of(owner));

        boolean updated = bookingService.updateStatus(
                101L, BookingStatus.CONFIRMED, "  Đã sắp xếp phòng  ", "admin@example.test");

        assertTrue(updated);
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals("Đã sắp xếp phòng", historyCaptor.getValue().getNote());
        assertEquals("CONFIRMED", historyCaptor.getValue().getToStatus());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CONFIRMED"), contains("#101 (2 gói)"), contains("#101 (2 packages)"), eq("/booking/list"));
    }

    @Test
    @DisplayName("updateStatus lưu NULL nếu note chỉ có khoảng trắng")
    @Tag("regression")
    void updateStatus_blankNote_recordsNullInHistory() {
        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.transitionFromPending(eq(101L), eq("REJECTED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(new BookingEntity());
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.empty());

        assertTrue(bookingService.updateStatus(101L, BookingStatus.REJECTED, "   ", "admin@example.test"));
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals(null, historyCaptor.getValue().getNote());
    }

    @Test
    @DisplayName("updateStatus từ chối note vượt quá 500 ký tự")
    @Tag("regression")
    void updateStatus_noteTooLong_throwsIllegalArgumentException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "a".repeat(501), "admin@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
    }

    @Test
    @DisplayName("updateStatus không cho chuyển sang PENDING hoặc booking stale")
    @Tag("regression")
    void updateStatus_pendingOrStale_returnsFalseWithoutHistory() {
        assertFalse(bookingService.updateStatus(101L, BookingStatus.PENDING, "note", "admin@example.test"));

        AccountEntity admin = new AccountEntity();
        admin.setId(10L);
        when(accountRepository.findByEmail("admin@example.test")).thenReturn(Optional.of(admin));
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(0);

        assertFalse(bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "note", "admin@example.test"));
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("updateStatus trả false an toàn khi không tìm thấy tài khoản admin")
    @Tag("regression")
    void updateStatus_unknownAdmin_returnsFalseInsteadOfThrowing() {
        when(accountRepository.findByEmail("missing@example.test")).thenReturn(Optional.empty());

        assertFalse(bookingService.updateStatus(101L, BookingStatus.CONFIRMED, "note", "missing@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
    }

    @Test
    @DisplayName("findDetailById cộng tổng thời lượng các gói và gắn lịch sử thay đổi trạng thái")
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
    @DisplayName("createFromCart khóa tài khoản và giỏ hàng, lưu booking và chuyển giỏ sang CONVERTED")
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
        item.setPreferredDate(LocalDate.now().plusDays(2));
        item.setPreferredTime("09:00–11:00");
        item.setNote("  Tư vấn CV  ");
        CheckoutForm form = new CheckoutForm();
        form.setFullName("  Sinh viên A  ");
        form.setItems(List.of(item));

        BookingRecord record = bookingService.createFromCart(form, "student@example.test");

        assertEquals(501L, record.getId());
        assertEquals("Sinh viên A", record.getFullName());
        assertEquals(1, record.getItems().size());
        assertEquals("Tư vấn CV", record.getItems().get(0).getNote());
        verify(accountRepository).lockByEmail("student@example.test");
        verify(cartRepository).markConverted(eq(77L), eq(5L), any());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CREATED"), contains("#501"), contains("#501"), eq("/booking/list"));
        verify(notificationService).notifyAccount(
                eq(22L), eq("BOOKING_ASSIGNED"), contains("#501"), contains("#501"), eq("/consultant/schedule/501"));
    }

    @Test
    @DisplayName("createFromCart từ chối khi khung giờ không nằm trong danh sách cho phép")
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
    @DisplayName("updateStatusForConsultant chỉ cho phép chuyên viên xác nhận booking được phân công cho mình")
    @Tag("smoke")
    void updateStatusForConsultant_ownedBooking_updatesRecordsHistoryAndNotifiesStudent() {
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        consultantAccount.setEmail("consultant@example.test");
        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setAccount(consultantAccount);

        when(consultantRepository.findByAccountEmail("consultant@example.test")).thenReturn(Optional.of(consultant));
        when(bookingRepository.existsByIdAndConsultantId(101L, 2)).thenReturn(true);
        when(bookingRepository.transitionFromPending(eq(101L), eq("CONFIRMED"), any())).thenReturn(1);
        when(bookingRepository.getReferenceById(101L)).thenReturn(new BookingEntity());
        BookingOwnerProjection owner = mock(BookingOwnerProjection.class);
        when(owner.getAccountId()).thenReturn(5L);
        when(owner.getItemCount()).thenReturn(1);
        when(bookingRepository.findOwnerProjection(101L)).thenReturn(Optional.of(owner));

        boolean updated = bookingService.updateStatusForConsultant(
                101L, BookingStatus.CONFIRMED, "  Hẹn gặp bạn lúc 9h  ", "consultant@example.test");

        assertTrue(updated);
        ArgumentCaptor<BookingStatusHistoryEntity> historyCaptor =
                ArgumentCaptor.forClass(BookingStatusHistoryEntity.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertEquals(consultantAccount, historyCaptor.getValue().getChangedBy());
        assertEquals("Hẹn gặp bạn lúc 9h", historyCaptor.getValue().getNote());
        verify(notificationService).notifyAccount(
                eq(5L), eq("BOOKING_CONFIRMED"), contains("#101"), contains("#101"), eq("/booking/list"));
    }

    @Test
    @DisplayName("updateStatusForConsultant chặn chuyên viên cập nhật booking của chuyên viên khác")
    @Tag("regression")
    void updateStatusForConsultant_notAssignedToConsultant_returnsFalseWithoutTransition() {
        AccountEntity consultantAccount = new AccountEntity();
        consultantAccount.setId(22L);
        ConsultantEntity consultant = new ConsultantEntity();
        consultant.setId(2);
        consultant.setAccount(consultantAccount);

        when(consultantRepository.findByAccountEmail("consultant@example.test")).thenReturn(Optional.of(consultant));
        when(bookingRepository.existsByIdAndConsultantId(202L, 2)).thenReturn(false);

        assertFalse(bookingService.updateStatusForConsultant(
                202L, BookingStatus.CONFIRMED, "ok", "consultant@example.test"));
        verify(bookingRepository, never()).transitionFromPending(anyLong(), any(), any());
        verify(historyRepository, never()).save(any());
    }

    @Test
    @DisplayName("findForConsultant và countPendingForConsultant trả rỗng/0 khi tài khoản chưa liên kết chuyên viên")
    @Tag("regression")
    void consultantScheduleQueries_unlinkedAccount_returnEmptyAndZero() {
        when(consultantRepository.findByAccountEmail("unlinked@example.test")).thenReturn(Optional.empty());

        assertTrue(bookingService.findForConsultant("unlinked@example.test", BookingStatus.PENDING, null).isEmpty());
        assertEquals(0L, bookingService.countPendingForConsultant("unlinked@example.test"));
        assertTrue(bookingService.findDetailForConsultant(101L, "unlinked@example.test").isEmpty());
    }
}
