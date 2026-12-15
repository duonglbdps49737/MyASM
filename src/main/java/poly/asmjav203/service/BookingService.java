package poly.asmjav203.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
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
import poly.asmjav203.model.BookingDecisionResult;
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
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Roles;
import poly.asmjav203.support.Texts;

@Service
public class BookingService {
    public static final int MAX_STATUS_NOTE_LENGTH = 500;
    public static final List<String> BLOCKING_SLOT_STATUSES =
            List.of(BookingStatus.PENDING.name(), BookingStatus.CONFIRMED.name());
    public static final List<String> CONFIRMED_SLOT_STATUSES =
            List.of(BookingStatus.CONFIRMED.name());
    private static final int MAX_CONTACT_NAME_LENGTH = 100;
    private static final int MAX_ITEM_NOTE_LENGTH = 255;

    private final AccountRepository accountRepository;
    private final BookingRepository bookingRepository;
    private final BookingItemRepository bookingItemRepository;
    private final BookingStatusHistoryRepository historyRepository;
    private final ShoppingCartRepository cartRepository;
    private final ShoppingCartItemRepository cartItemRepository;
    private final PackageRepository packageRepository;
    private final ConsultantRepository consultantRepository;
    private final NotificationService notificationService;
    private final Clock clock;

    public BookingService(
            AccountRepository accountRepository,
            BookingRepository bookingRepository,
            BookingItemRepository bookingItemRepository,
            BookingStatusHistoryRepository historyRepository,
            ShoppingCartRepository cartRepository,
            ShoppingCartItemRepository cartItemRepository,
            PackageRepository packageRepository,
            ConsultantRepository consultantRepository,
            NotificationService notificationService,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.bookingRepository = bookingRepository;
        this.bookingItemRepository = bookingItemRepository;
        this.historyRepository = historyRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.packageRepository = packageRepository;
        this.consultantRepository = consultantRepository;
        this.notificationService = notificationService;
        this.clock = clock;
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

        if (ConsultationTimeSlot.isPastLabel(form.getPreferredDate(), form.getPreferredTime(), clock)) {
            throw BookingSlotConflictException.past(
                    null, consultant.getId(), form.getPreferredDate(), form.getPreferredTime());
        }

        consultantRepository.lockById(consultant.getId())
                .orElseThrow(() -> new IllegalArgumentException("The selected consultant is unavailable."));
        boolean occupied = bookingItemRepository.existsOccupiedSlot(
                consultant.getId(), form.getPreferredDate(), form.getPreferredTime(), BLOCKING_SLOT_STATUSES);
        if (occupied) {
            throw BookingSlotConflictException.occupied(
                    null, consultant.getId(), form.getPreferredDate(), form.getPreferredTime());
        }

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
    public List<BookingRecord> createFromCart(CheckoutForm form, String accountEmail) {
        AccountEntity account = accountRepository.lockByEmail(accountEmail)
                .orElseThrow(() -> new IllegalStateException("The signed-in account no longer exists."));
        ShoppingCartEntity cart = cartRepository.lockActiveByAccountId(account.getId(), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The active cart is empty or unavailable."));

        Map<Long, IndexedCheckoutSelection> selectionById = validateCheckoutSelections(form, clock);
        String language = Languages.current();
        List<CartItem> cartItems = cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(cart.getId()).stream()
                .map(entity -> CatalogMapper.toCartItem(entity, language))
                .toList();
        validateCartMatchesSelections(cartItems, selectionById.keySet());

        String contactName = Texts.trimToEmpty(form.getFullName());
        if (contactName.isEmpty() || contactName.length() > MAX_CONTACT_NAME_LENGTH) {
            throw new IllegalArgumentException("A valid contact name is required.");
        }

        List<Integer> sortedConsultantIds = cartItems.stream()
                .map(CartItem::getConsultantId)
                .distinct()
                .sorted()
                .toList();
        List<ConsultantEntity> lockedConsultants = consultantRepository.lockByIdInOrderByIdAsc(sortedConsultantIds);
        if (lockedConsultants.size() != sortedConsultantIds.size()) {
            throw new IllegalArgumentException("The cart changed or contains an unavailable package.");
        }

        List<BookingSlotConflictException.SlotViolation> violations = new ArrayList<>();
        Map<SlotKey, Integer> seenSlots = new LinkedHashMap<>();
        for (CartItem item : cartItems) {
            IndexedCheckoutSelection indexed = selectionById.get(item.getId());
            CheckoutItemForm selection = indexed.selection();
            LocalDate preferredDate = selection.getPreferredDate();
            String preferredTime = selection.getPreferredTime();
            if (ConsultationTimeSlot.isPastLabel(preferredDate, preferredTime, clock)) {
                violations.add(new BookingSlotConflictException.SlotViolation(
                        indexed.index(),
                        item.getConsultantId(),
                        preferredDate,
                        preferredTime,
                        BookingSlotConflictException.CODE_PAST));
                continue;
            }
            SlotKey key = new SlotKey(item.getConsultantId(), preferredDate, preferredTime);
            if (seenSlots.putIfAbsent(key, indexed.index()) != null) {
                violations.add(new BookingSlotConflictException.SlotViolation(
                        indexed.index(),
                        item.getConsultantId(),
                        preferredDate,
                        preferredTime,
                        BookingSlotConflictException.CODE_DUPLICATE_IN_CART));
                continue;
            }
            if (bookingItemRepository.existsOccupiedSlot(
                    item.getConsultantId(), preferredDate, preferredTime, BLOCKING_SLOT_STATUSES)) {
                violations.add(new BookingSlotConflictException.SlotViolation(
                        indexed.index(),
                        item.getConsultantId(),
                        preferredDate,
                        preferredTime,
                        BookingSlotConflictException.CODE_OCCUPIED));
            }
        }
        if (!violations.isEmpty()) {
            throw new BookingSlotConflictException(violations);
        }

        Map<Integer, List<BookingItemEntity>> itemsByConsultant = new LinkedHashMap<>();
        for (CartItem item : cartItems) {
            CheckoutItemForm selection = selectionById.get(item.getId()).selection();
            BookingItemEntity bookingItem = buildItem(
                    item.getPackageId(),
                    item.getConsultantId(),
                    item.getName(),
                    item.getConsultantName(),
                    item.getPrice(),
                    item.getDurationMinutes(),
                    selection.getPreferredDate(),
                    selection.getPreferredTime(),
                    Texts.trimToNull(selection.getNote()));
            itemsByConsultant.computeIfAbsent(item.getConsultantId(), ignored -> new ArrayList<>()).add(bookingItem);
        }

        List<BookingRecord> createdBookings = new ArrayList<>();
        List<Integer> createdConsultantOrder = new ArrayList<>();
        for (Map.Entry<Integer, List<BookingItemEntity>> entry : itemsByConsultant.entrySet()) {
            createdBookings.add(persistBooking(account, contactName, accountEmail, entry.getValue()));
            createdConsultantOrder.add(entry.getKey());
        }

        int converted = cartRepository.markConverted(cart.getId(), account.getId(), LocalDateTime.now(ZoneOffset.UTC));
        if (converted != 1) {
            throw new IllegalArgumentException("The active cart has already been checked out.");
        }
        for (int i = 0; i < createdBookings.size(); i++) {
            BookingRecord created = createdBookings.get(i);
            notifyBookingCreated(
                    account.getId(),
                    created.getId(),
                    contactName,
                    created.getItems(),
                    Set.of(createdConsultantOrder.get(i)));
        }
        return List.copyOf(createdBookings);
    }

    @Transactional(readOnly = true)
    public OccupiedSlotsResponse findUnavailableTimeSlots(Integer consultantId, LocalDate date) {
        if (consultantId == null || date == null) {
            return new OccupiedSlotsResponse(List.of(), List.of(), List.of());
        }
        Set<String> occupiedSet = new LinkedHashSet<>(
                bookingItemRepository.findOccupiedTimes(consultantId, date, BLOCKING_SLOT_STATUSES));
        Set<String> pastSet = ConsultationTimeSlot.pastLabelsFor(date, clock);
        List<String> occupied = ConsultationTimeSlot.labels().stream()
                .filter(occupiedSet::contains)
                .toList();
        List<String> past = ConsultationTimeSlot.labels().stream()
                .filter(pastSet::contains)
                .toList();
        List<String> unavailable = ConsultationTimeSlot.labels().stream()
                .filter(label -> occupiedSet.contains(label) || pastSet.contains(label))
                .toList();
        return new OccupiedSlotsResponse(occupied, past, unavailable);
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
        return bookings.stream()
                .map(entity -> toBookingRecord(entity, hasLinkedConsultant(entity)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<BookingRecord> findByEmail(String email) {
        return bookingRepository.findByAccountEmailOrderByCreatedAtDescIdDesc(email).stream()
                .map(entity -> toBookingRecord(entity, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<BookingDetail> findDetailById(long bookingId) {
        return bookingRepository.findWithItemsById(bookingId)
                .map(entity -> toBookingDetail(entity, hasLinkedConsultant(entity)));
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
                        .map(entity -> toBookingRecord(entity, false))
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
                        .map(entity -> toBookingDetail(entity, false)));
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
    public BookingDecisionResult updateStatus(long bookingId, BookingStatus targetStatus, String adminEmail) {
        return updateStatus(bookingId, targetStatus, null, adminEmail);
    }

    @Transactional
    public BookingDecisionResult updateStatus(
            long bookingId, BookingStatus targetStatus, String note, String adminEmail) {
        if (!isDecisionStatus(targetStatus)) {
            return BookingDecisionResult.STALE;
        }
        String normalizedNote = validateStatusNote(note);
        Optional<AccountEntity> admin = accountRepository.findByEmail(adminEmail);
        if (admin.isEmpty()) {
            return BookingDecisionResult.STALE;
        }
        Optional<BookingEntity> bookingOpt = bookingRepository.findWithItemsById(bookingId);
        if (bookingOpt.isEmpty() || !BookingStatus.PENDING.name().equals(bookingOpt.get().getStatus())) {
            return BookingDecisionResult.STALE;
        }
        BookingEntity booking = bookingOpt.get();
        if (targetStatus == BookingStatus.CONFIRMED) {
            if (hasLinkedConsultant(booking)) {
                return BookingDecisionResult.CONSULTANT_APPROVAL_REQUIRED;
            }
            if (hasConfirmedSlotConflict(booking)) {
                return BookingDecisionResult.SLOT_CONFLICT;
            }
        }
        return applyStatusTransition(bookingId, targetStatus, normalizedNote, admin.get());
    }

    @Transactional
    public BookingDecisionResult updateStatusForConsultant(
            long bookingId, BookingStatus targetStatus, String note, String consultantEmail) {
        if (!isDecisionStatus(targetStatus)) {
            return BookingDecisionResult.STALE;
        }
        String normalizedNote = validateStatusNote(note);
        Optional<ConsultantEntity> consultantOpt = consultantRepository.findByAccountEmail(consultantEmail);
        if (consultantOpt.isEmpty() || consultantOpt.get().getAccount() == null) {
            return BookingDecisionResult.STALE;
        }
        ConsultantEntity consultant = consultantOpt.get();
        Optional<BookingEntity> bookingOpt =
                bookingRepository.findWithItemsByIdAndConsultantId(bookingId, consultant.getId());
        if (bookingOpt.isEmpty() || !BookingStatus.PENDING.name().equals(bookingOpt.get().getStatus())) {
            return BookingDecisionResult.STALE;
        }
        BookingEntity booking = bookingOpt.get();
        if (targetStatus == BookingStatus.CONFIRMED && hasConfirmedSlotConflict(booking)) {
            return BookingDecisionResult.SLOT_CONFLICT;
        }
        return applyStatusTransition(bookingId, targetStatus, normalizedNote, consultant.getAccount());
    }

    // ---------------------------------------------------------------- internals

    private static boolean hasLinkedConsultant(BookingEntity booking) {
        return booking.getItems().stream()
                .map(BookingItemEntity::getConsultant)
                .filter(Objects::nonNull)
                .anyMatch(consultant -> consultant.getAccount() != null);
    }

    private boolean hasConfirmedSlotConflict(BookingEntity booking) {
        List<Integer> consultantIds = booking.getItems().stream()
                .map(BookingItemEntity::getConsultant)
                .filter(Objects::nonNull)
                .map(ConsultantEntity::getId)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        if (!consultantIds.isEmpty()) {
            consultantRepository.lockByIdInOrderByIdAsc(consultantIds);
        }
        for (BookingItemEntity item : booking.getItems()) {
            if (item.getConsultant() == null || item.getConsultant().getId() == null) {
                continue;
            }
            boolean conflict = bookingItemRepository.existsOccupiedSlotExcludingBooking(
                    item.getConsultant().getId(),
                    item.getPreferredDate(),
                    item.getPreferredTime(),
                    CONFIRMED_SLOT_STATUSES,
                    booking.getId());
            if (conflict) {
                return true;
            }
        }
        return false;
    }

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

    private BookingDecisionResult applyStatusTransition(
            long bookingId, BookingStatus targetStatus, String normalizedNote, AccountEntity actor) {
        int updated = bookingRepository.transitionFromPending(
                bookingId, targetStatus.name(), LocalDateTime.now(ZoneOffset.UTC));
        if (updated != 1) {
            return BookingDecisionResult.STALE;
        }

        BookingStatusHistoryEntity history = new BookingStatusHistoryEntity();
        history.setBooking(bookingRepository.getReferenceById(bookingId));
        history.setChangedBy(actor);
        history.setFromStatus(BookingStatus.PENDING.name());
        history.setToStatus(targetStatus.name());
        history.setNote(normalizedNote);
        historyRepository.save(history);

        notifyStudentStatusChange(bookingId, targetStatus, normalizedNote);
        return BookingDecisionResult.UPDATED;
    }

    private BookingDetail toBookingDetail(BookingEntity entity, boolean consultantApprovalRequired) {
        BookingRecord record = toBookingRecord(entity, consultantApprovalRequired);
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
        return toBookingRecord(saved, false);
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

    private static BookingRecord toBookingRecord(BookingEntity entity, boolean consultantApprovalRequired) {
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
                entity.getStatus(),
                consultantApprovalRequired);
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

    private record IndexedCheckoutSelection(int index, CheckoutItemForm selection) {
    }

    private record SlotKey(Integer consultantId, LocalDate preferredDate, String preferredTime) {
    }

    private static Map<Long, IndexedCheckoutSelection> validateCheckoutSelections(CheckoutForm form, Clock clock) {
        List<CheckoutItemForm> selections = form == null || form.getItems() == null ? List.of() : form.getItems();
        if (selections.isEmpty() || selections.stream().anyMatch(item -> item == null || item.getCartItemId() == null)) {
            throw new IllegalArgumentException("Checkout must include every item in the active cart.");
        }
        LocalDate today = LocalDate.now(clock);
        Map<Long, IndexedCheckoutSelection> byId = new LinkedHashMap<>();
        for (int index = 0; index < selections.size(); index++) {
            CheckoutItemForm selection = selections.get(index);
            if (byId.put(selection.getCartItemId(), new IndexedCheckoutSelection(index, selection)) != null) {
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
