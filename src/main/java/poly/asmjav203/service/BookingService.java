package poly.asmjav203.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.BookingEntity;
import poly.asmjav203.entity.BookingItemEntity;
import poly.asmjav203.entity.BookingStatusHistoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.ShoppingCartEntity;
import poly.asmjav203.model.BookingDetail;
import poly.asmjav203.model.BookingForm;
import poly.asmjav203.model.BookingItemRecord;
import poly.asmjav203.model.BookingRecord;
import poly.asmjav203.model.BookingStatus;
import poly.asmjav203.model.BookingStatusHistoryEntry;
import poly.asmjav203.model.CartItem;
import poly.asmjav203.model.CheckoutForm;
import poly.asmjav203.model.CheckoutItemForm;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.BookingRepository;
import poly.asmjav203.repository.BookingRepository.BookingOwnerProjection;
import poly.asmjav203.repository.BookingStatusHistoryRepository;
import poly.asmjav203.repository.ConsultantRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.ShoppingCartItemRepository;
import poly.asmjav203.repository.ShoppingCartRepository;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Roles;
import poly.asmjav203.support.Texts;

@Service
public class BookingService {
    public static final int MAX_STATUS_NOTE_LENGTH = 500;
    private static final int MAX_CONTACT_NAME_LENGTH = 100;
    private static final int MAX_ITEM_NOTE_LENGTH = 255;

    private final AccountRepository accountRepository;
    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final ShoppingCartRepository cartRepository;
    private final ShoppingCartItemRepository cartItemRepository;
    private final PackageRepository packageRepository;
    private final ConsultantRepository consultantRepository;
    private final NotificationService notificationService;

    public BookingService(
            AccountRepository accountRepository,
            BookingRepository bookingRepository,
            BookingStatusHistoryRepository historyRepository,
            ShoppingCartRepository cartRepository,
            ShoppingCartItemRepository cartItemRepository,
            PackageRepository packageRepository,
            ConsultantRepository consultantRepository,
            NotificationService notificationService) {
        this.accountRepository = accountRepository;
        this.bookingRepository = bookingRepository;
        this.historyRepository = historyRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.packageRepository = packageRepository;
        this.consultantRepository = consultantRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public BookingRecord create(
            BookingForm form,
            ConsultationPackage consultationPackage,
            Consultant consultant,
            String accountEmail) {
        AccountEntity account = accountRepository.findByEmail(accountEmail)
                .orElseThrow(() -> new IllegalStateException("The signed-in account no longer exists."));
        String contactName = Texts.trimToEmpty(form.getFullName());

        BookingItemEntity item = buildItem(
                consultationPackage.getId(),
                consultant.getId(),
                consultationPackage.getName(),
                consultant.getName(),
                consultationPackage.getPrice(),
                consultationPackage.getDurationMinutes(),
                form.getPreferredDate(),
                form.getPreferredTime(),
                Texts.trimToNull(form.getNote()));

        BookingRecord created = persistBooking(account, contactName, accountEmail, List.of(item));
        notifyBookingCreated(account.getId(), created.getId(), contactName, created.getItems(), Set.of(consultant.getId()));
        return created;
    }

    @Transactional
    public BookingRecord createFromCart(CheckoutForm form, String accountEmail) {
        AccountEntity account = accountRepository.lockByEmail(accountEmail)
                .orElseThrow(() -> new IllegalStateException("The signed-in account no longer exists."));
        ShoppingCartEntity cart = cartRepository.lockActiveByAccountId(account.getId(), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The active cart is empty or unavailable."));

        Map<Long, CheckoutItemForm> selectionById = validateCheckoutSelections(form);
        String language = Languages.current();
        List<CartItem> cartItems = cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(cart.getId()).stream()
                .map(entity -> CatalogMapper.toCartItem(entity, language))
                .toList();
        validateCartMatchesSelections(cartItems, selectionById.keySet());

        String contactName = Texts.trimToEmpty(form.getFullName());
        if (contactName.isEmpty() || contactName.length() > MAX_CONTACT_NAME_LENGTH) {
            throw new IllegalArgumentException("A valid contact name is required.");
        }

        List<BookingItemEntity> bookingItems = cartItems.stream()
                .map(item -> {
                    CheckoutItemForm selection = selectionById.get(item.getId());
                    return buildItem(
                            item.getPackageId(),
                            item.getConsultantId(),
                            item.getName(),
                            item.getConsultantName(),
                            item.getPrice(),
                            item.getDurationMinutes(),
                            selection.getPreferredDate(),
                            selection.getPreferredTime(),
                            Texts.trimToNull(selection.getNote()));
                })
                .toList();

        BookingRecord created = persistBooking(account, contactName, accountEmail, bookingItems);
        int converted = cartRepository.markConverted(cart.getId(), account.getId(), LocalDateTime.now(ZoneOffset.UTC));
        if (converted != 1) {
            throw new IllegalArgumentException("The active cart has already been checked out.");
        }
        Set<Integer> consultantIds = cartItems.stream()
                .map(CartItem::getConsultantId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        notifyBookingCreated(account.getId(), created.getId(), contactName, created.getItems(), consultantIds);
        return created;
    }

    @Transactional(readOnly = true)
    public List<BookingRecord> findAll() {
        return findAll(null);
    }

    @Transactional(readOnly = true)
    public List<BookingRecord> findAll(BookingStatus statusFilter) {
        List<BookingEntity> bookings = statusFilter == null
                ? bookingRepository.findAllByOrderByCreatedAtDescIdDesc()
                : bookingRepository.findByStatusOrderByCreatedAtDescIdDesc(statusFilter.name());
        return bookings.stream().map(BookingService::toBookingRecord).toList();
    }

    @Transactional(readOnly = true)
    public List<BookingRecord> findByEmail(String email) {
        return bookingRepository.findByAccountEmailOrderByCreatedAtDescIdDesc(email).stream()
                .map(BookingService::toBookingRecord)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<BookingDetail> findDetailById(long bookingId) {
        return bookingRepository.findWithItemsById(bookingId).map(this::toBookingDetail);
    }

    @Transactional(readOnly = true)
    public Optional<Consultant> findConsultantProfile(String accountEmail) {
        String language = Languages.current();
        return consultantRepository.findByAccountEmail(accountEmail)
                .map(entity -> CatalogMapper.toConsultant(entity, language));
    }

    @Transactional(readOnly = true)
    public List<BookingRecord> findForConsultant(
            String accountEmail, BookingStatus statusFilter, LocalDate dateFilter) {
        return consultantRepository.findByAccountEmail(accountEmail)
                .map(consultant -> bookingRepository
                        .findByConsultantSchedule(
                                consultant.getId(),
                                statusFilter == null ? null : statusFilter.name(),
                                dateFilter)
                        .stream()
                        .map(BookingService::toBookingRecord)
                        .toList())
                .orElse(List.of());
    }

    @Transactional(readOnly = true)
    public long countPendingForConsultant(String accountEmail) {
        return consultantRepository.findByAccountEmail(accountEmail)
                .map(consultant -> bookingRepository.countPendingByConsultantId(consultant.getId()))
                .orElse(0L);
    }

    @Transactional(readOnly = true)
    public Optional<BookingDetail> findDetailForConsultant(long bookingId, String accountEmail) {
        return consultantRepository.findByAccountEmail(accountEmail)
                .flatMap(consultant -> bookingRepository
                        .findWithItemsByIdAndConsultantId(bookingId, consultant.getId())
                        .map(this::toBookingDetail));
    }

    @Transactional(readOnly = true)
    public String findContactName(String accountEmail) {
        return accountRepository.findByEmail(accountEmail)
                .map(AccountEntity::getFullName)
                .orElse("");
    }

    @Transactional(readOnly = true)
    public long countAll() {
        return bookingRepository.count();
    }

    @Transactional(readOnly = true)
    public long countPending() {
        return bookingRepository.countByStatus(BookingStatus.PENDING.name());
    }

    @Transactional
    public boolean updateStatus(long bookingId, BookingStatus targetStatus, String adminEmail) {
        return updateStatus(bookingId, targetStatus, null, adminEmail);
    }

    @Transactional
    public boolean updateStatus(long bookingId, BookingStatus targetStatus, String note, String adminEmail) {
        if (!isDecisionStatus(targetStatus)) {
            return false;
        }
        String normalizedNote = validateStatusNote(note);
        Optional<AccountEntity> admin = accountRepository.findByEmail(adminEmail);
        if (admin.isEmpty()) {
            return false;
        }
        return applyStatusTransition(bookingId, targetStatus, normalizedNote, admin.get());
    }

    @Transactional
    public boolean updateStatusForConsultant(
            long bookingId, BookingStatus targetStatus, String note, String consultantEmail) {
        if (!isDecisionStatus(targetStatus)) {
            return false;
        }
        String normalizedNote = validateStatusNote(note);
        Optional<ConsultantEntity> consultantOpt = consultantRepository.findByAccountEmail(consultantEmail);
        if (consultantOpt.isEmpty() || consultantOpt.get().getAccount() == null) {
            return false;
        }
        ConsultantEntity consultant = consultantOpt.get();
        if (!bookingRepository.existsByIdAndConsultantId(bookingId, consultant.getId())) {
            return false;
        }
        return applyStatusTransition(bookingId, targetStatus, normalizedNote, consultant.getAccount());
    }

    // ---------------------------------------------------------------- internals

    private static boolean isDecisionStatus(BookingStatus targetStatus) {
        return targetStatus != null && targetStatus != BookingStatus.PENDING;
    }

    private static String validateStatusNote(String note) {
        String normalizedNote = Texts.trimToNull(note);
        if (normalizedNote != null && normalizedNote.length() > MAX_STATUS_NOTE_LENGTH) {
            throw new IllegalArgumentException("Status note must be 500 characters or fewer.");
        }
        return normalizedNote;
    }

    private boolean applyStatusTransition(
            long bookingId, BookingStatus targetStatus, String normalizedNote, AccountEntity actor) {
        int updated = bookingRepository.transitionFromPending(
                bookingId, targetStatus.name(), LocalDateTime.now(ZoneOffset.UTC));
        if (updated != 1) {
            return false;
        }

        BookingStatusHistoryEntity history = new BookingStatusHistoryEntity();
        history.setBooking(bookingRepository.getReferenceById(bookingId));
        history.setChangedBy(actor);
        history.setFromStatus(BookingStatus.PENDING.name());
        history.setToStatus(targetStatus.name());
        history.setNote(normalizedNote);
        historyRepository.save(history);

        notifyStudentStatusChange(bookingId, targetStatus, normalizedNote);
        return true;
    }

    private BookingDetail toBookingDetail(BookingEntity entity) {
        BookingRecord record = toBookingRecord(entity);
        int totalDuration = record.getItems().stream()
                .map(BookingItemRecord::getDurationMinutes)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        List<BookingStatusHistoryEntry> history = historyRepository
                .findByBookingIdOrderByChangedAtDescIdDesc(entity.getId())
                .stream()
                .map(BookingService::toHistoryEntry)
                .toList();
        return new BookingDetail(record, totalDuration, entity.getUpdatedAt(), history);
    }

    private BookingRecord persistBooking(
            AccountEntity account, String contactName, String contactEmail, List<BookingItemEntity> items) {
        BookingEntity booking = new BookingEntity();
        booking.setAccount(account);
        booking.setContactName(contactName);
        booking.setContactEmail(contactEmail);
        booking.setStatus(BookingStatus.PENDING.name());
        items.forEach(booking::addItem);

        BookingStatusHistoryEntity initialHistory = new BookingStatusHistoryEntity();
        initialHistory.setBooking(booking);
        initialHistory.setChangedBy(account);
        initialHistory.setFromStatus(null);
        initialHistory.setToStatus(BookingStatus.PENDING.name());
        booking.getStatusHistory().add(initialHistory);

        BookingEntity saved = bookingRepository.saveAndFlush(booking);
        return toBookingRecord(saved);
    }

    private BookingItemEntity buildItem(
            int packageId,
            int consultantId,
            String packageName,
            String consultantName,
            java.math.BigDecimal price,
            int durationMinutes,
            LocalDate preferredDate,
            String preferredTime,
            String note) {
        BookingItemEntity item = new BookingItemEntity();
        item.setConsultationPackage(packageRepository.getReferenceById(packageId));
        item.setConsultant(consultantRepository.getReferenceById(consultantId));
        item.setPackageNameSnapshot(packageName);
        item.setConsultantNameSnapshot(consultantName);
        item.setPriceSnapshot(price);
        item.setDurationSnapshot(durationMinutes);
        item.setPreferredDate(preferredDate);
        item.setPreferredTime(preferredTime);
        item.setNote(note);
        return item;
    }

    private static BookingRecord toBookingRecord(BookingEntity entity) {
        List<BookingItemRecord> items = entity.getItems().stream()
                .map(item -> new BookingItemRecord(
                        item.getId(),
                        item.getPackageNameSnapshot(),
                        item.getConsultantNameSnapshot(),
                        item.getPriceSnapshot(),
                        item.getDurationSnapshot(),
                        item.getPreferredDate(),
                        item.getPreferredTime(),
                        item.getNote()))
                .toList();
        LocalDate createdDate = entity.getCreatedAt() == null ? LocalDate.now() : entity.getCreatedAt().toLocalDate();
        return new BookingRecord(
                entity.getId(),
                entity.getContactName(),
                entity.getContactEmail(),
                items,
                createdDate,
                entity.getStatus());
    }

    private static BookingStatusHistoryEntry toHistoryEntry(BookingStatusHistoryEntity entity) {
        return new BookingStatusHistoryEntry(
                entity.getId(),
                entity.getFromStatus(),
                entity.getToStatus(),
                entity.getChangedBy().getEmail(),
                entity.getChangedBy().getFullName(),
                entity.getChangedAt(),
                entity.getNote());
    }

    private static Map<Long, CheckoutItemForm> validateCheckoutSelections(CheckoutForm form) {
        List<CheckoutItemForm> selections = form == null || form.getItems() == null ? List.of() : form.getItems();
        if (selections.isEmpty() || selections.stream().anyMatch(item -> item == null || item.getCartItemId() == null)) {
            throw new IllegalArgumentException("Checkout must include every item in the active cart.");
        }
        LocalDate today = LocalDate.now();
        Map<Long, CheckoutItemForm> byId = new LinkedHashMap<>();
        for (CheckoutItemForm selection : selections) {
            if (byId.put(selection.getCartItemId(), selection) != null) {
                throw new IllegalArgumentException("A cart item can only be checked out once.");
            }
            if (selection.getPreferredDate() == null
                    || selection.getPreferredDate().isBefore(today)
                    || selection.getPreferredTime() == null
                    || !BookingForm.TIME_SLOTS.contains(selection.getPreferredTime())
                    || (selection.getNote() != null && selection.getNote().length() > MAX_ITEM_NOTE_LENGTH)) {
                throw new IllegalArgumentException("Each cart item must have a valid date, time, and note.");
            }
        }
        return byId;
    }

    private static void validateCartMatchesSelections(List<CartItem> cartItems, Set<Long> selectedItemIds) {
        Set<Long> cartItemIds = cartItems.stream().map(CartItem::getId).collect(Collectors.toSet());
        Set<Integer> packageIds = cartItems.stream().map(CartItem::getPackageId).collect(Collectors.toSet());
        if (cartItems.isEmpty()
                || cartItems.stream().anyMatch(item -> !item.isActive())
                || packageIds.size() != cartItems.size()
                || !cartItemIds.equals(selectedItemIds)) {
            throw new IllegalArgumentException("The cart changed or contains an unavailable package.");
        }
    }

    private void notifyBookingCreated(
            long accountId,
            long bookingId,
            String contactName,
            List<BookingItemRecord> items,
            Set<Integer> consultantIds) {
        String summaryVi = items.size() == 1 ? items.get(0).getPackageName() : items.size() + " gói tư vấn";
        String summaryEn = items.size() == 1 ? items.get(0).getPackageName() : items.size() + " packages";
        notificationService.notifyAccount(
                accountId,
                "BOOKING_CREATED",
                "Yêu cầu đặt lịch #" + bookingId + " (" + summaryVi + ") đang chờ xác nhận.",
                "Booking request #" + bookingId + " (" + summaryEn + ") is pending confirmation.",
                "/booking/list");
        notificationService.notifyRole(
                Roles.ADMIN,
                "BOOKING_CREATED",
                "Sinh viên " + contactName + " vừa đặt lịch #" + bookingId + " (" + summaryVi + ").",
                "Student " + contactName + " booked #" + bookingId + " (" + summaryEn + ").",
                "/admin/bookings/" + bookingId);
        if (consultantIds != null && !consultantIds.isEmpty()) {
            consultantRepository.findByIdInAndAccountIsNotNull(consultantIds).stream()
                    .map(ConsultantEntity::getAccount)
                    .filter(Objects::nonNull)
                    .map(AccountEntity::getId)
                    .filter(linkedAccountId -> !linkedAccountId.equals(accountId))
                    .distinct()
                    .forEach(linkedAccountId -> notificationService.notifyAccount(
                            linkedAccountId,
                            "BOOKING_ASSIGNED",
                            "Sinh viên " + contactName + " vừa đặt lịch #" + bookingId + " (" + summaryVi + ") với bạn.",
                            "Student " + contactName + " booked #" + bookingId + " (" + summaryEn + ") with you.",
                            "/consultant/schedule/" + bookingId));
        }
    }

    private void notifyStudentStatusChange(long bookingId, BookingStatus targetStatus, String normalizedNote) {
        Optional<BookingOwnerProjection> owner = bookingRepository.findOwnerProjection(bookingId);
        if (owner.isEmpty()) {
            return;
        }
        int itemCount = owner.get().getItemCount();
        String labelVi = "#" + bookingId + " (" + itemCount + " gói)";
        String labelEn = "#" + bookingId + " (" + itemCount + (itemCount == 1 ? " package)" : " packages)");
        boolean confirmed = targetStatus == BookingStatus.CONFIRMED;
        String type = confirmed ? "BOOKING_CONFIRMED" : "BOOKING_REJECTED";
        String titleVi = confirmed
                ? "Lịch hẹn " + labelVi + " đã được xác nhận."
                : "Lịch hẹn " + labelVi + " đã bị từ chối."
                        + (normalizedNote != null ? " Lý do: " + normalizedNote : "");
        String titleEn = confirmed
                ? "Your booking " + labelEn + " has been confirmed."
                : "Your booking " + labelEn + " was rejected."
                        + (normalizedNote != null ? " Note: " + normalizedNote : "");
        notificationService.notifyAccount(owner.get().getAccountId(), type, titleVi, titleEn, "/booking/list");
    }
}
