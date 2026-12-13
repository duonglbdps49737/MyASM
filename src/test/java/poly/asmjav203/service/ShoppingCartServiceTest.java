package poly.asmjav203.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.CategoryEntity;
import poly.asmjav203.entity.ConsultantEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.ShoppingCartEntity;
import poly.asmjav203.entity.ShoppingCartItemEntity;
import poly.asmjav203.model.CartView;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.ShoppingCartItemRepository;
import poly.asmjav203.repository.ShoppingCartRepository;
import poly.asmjav203.service.ShoppingCartService.AddResult;

class ShoppingCartServiceTest {
    private AccountRepository accountRepository;
    private ShoppingCartRepository cartRepository;
    private ShoppingCartItemRepository cartItemRepository;
    private PackageRepository packageRepository;
    private ShoppingCartService cartService;

    @BeforeEach
    void setUp() {
        accountRepository = mock(AccountRepository.class);
        cartRepository = mock(ShoppingCartRepository.class);
        cartItemRepository = mock(ShoppingCartItemRepository.class);
        packageRepository = mock(PackageRepository.class);
        cartService = new ShoppingCartService(accountRepository, cartRepository, cartItemRepository, packageRepository);
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("findCart trả giỏ rỗng khi tài khoản chưa có giỏ ACTIVE")
    @Tag("smoke")
    void findCart_noActiveCart_returnsEmptyView() {
        when(cartRepository.findFirstByAccountEmailAndStatusOrderByUpdatedAtDescIdDesc(
                "student@example.test", ShoppingCartEntity.STATUS_ACTIVE))
                .thenReturn(Optional.empty());

        CartView cart = cartService.findCart("student@example.test");

        assertNull(cart.getCartId());
        assertTrue(cart.getItems().isEmpty());
        assertEquals(BigDecimal.ZERO, cart.getTotal());
    }

    @Test
    @DisplayName("findCart cộng đúng tổng tiền các gói trong giỏ")
    @Tag("smoke")
    void findCart_withItems_sumsTotalPrice() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        ShoppingCartEntity cartEntity = new ShoppingCartEntity();
        cartEntity.setId(10L);
        when(cartRepository.findFirstByAccountEmailAndStatusOrderByUpdatedAtDescIdDesc(
                "student@example.test", ShoppingCartEntity.STATUS_ACTIVE))
                .thenReturn(Optional.of(cartEntity));
        when(cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(10L)).thenReturn(List.of(
                cartItemEntity(1L, 1, "Gói 1", BigDecimal.valueOf(300000)),
                cartItemEntity(2L, 2, "Gói 2", BigDecimal.valueOf(450000))));

        CartView cart = cartService.findCart("student@example.test");

        assertEquals(10L, cart.getCartId());
        assertEquals(2, cart.getItems().size());
        assertEquals(BigDecimal.valueOf(750000), cart.getTotal());
        assertTrue(cart.canCheckout());
    }

    @Test
    @DisplayName("addPackage ném IllegalStateException khi tài khoản không tồn tại")
    @Tag("regression")
    void addPackage_missingAccount_throwsIllegalStateException() {
        when(accountRepository.lockByEmail("gone@example.test")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> cartService.addPackage(1, "gone@example.test"));
    }

    @Test
    @DisplayName("addPackage trả UNAVAILABLE khi gói không hoạt động")
    @Tag("smoke")
    void addPackage_inactivePackage_returnsUnavailable() {
        AccountEntity student = account(5L);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(packageRepository.findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(99))
                .thenReturn(Optional.empty());

        assertEquals(AddResult.UNAVAILABLE, cartService.addPackage(99, "student@example.test"));
    }

    @Test
    @DisplayName("addPackage khóa tài khoản và giỏ ACTIVE rồi thêm gói mới")
    @Tag("smoke")
    void addPackage_activePackage_locksAndAddsItem() {
        AccountEntity student = account(5L);
        ShoppingCartEntity cart = cart(20L, student);
        PackageEntity pkg = new PackageEntity();
        pkg.setId(1);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(packageRepository.findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(1))
                .thenReturn(Optional.of(pkg));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.existsByCartIdAndConsultationPackageId(20L, 1)).thenReturn(false);

        assertEquals(AddResult.ADDED, cartService.addPackage(1, "student@example.test"));
        verify(accountRepository).lockByEmail("student@example.test");
        verify(cartItemRepository).saveAndFlush(any(ShoppingCartItemEntity.class));
        verify(cartRepository).save(cart);
    }

    @Test
    @DisplayName("addPackage trả ALREADY_PRESENT khi gặp ràng buộc trùng lặp DB")
    @Tag("regression")
    void addPackage_duplicateKey_returnsAlreadyPresent() {
        AccountEntity student = account(5L);
        ShoppingCartEntity cart = cart(20L, student);
        PackageEntity pkg = new PackageEntity();
        pkg.setId(1);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(packageRepository.findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(1))
                .thenReturn(Optional.of(pkg));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.existsByCartIdAndConsultationPackageId(20L, 1)).thenReturn(false);
        when(cartItemRepository.saveAndFlush(any(ShoppingCartItemEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertEquals(AddResult.ALREADY_PRESENT, cartService.addPackage(1, "student@example.test"));
    }

    @Test
    @DisplayName("removeItem trả false an toàn khi tài khoản không tồn tại")
    @Tag("regression")
    void removeItem_missingAccount_returnsFalse() {
        when(accountRepository.lockByEmail("missing@example.test")).thenReturn(Optional.empty());

        assertFalse(cartService.removeItem(10L, "missing@example.test"));
        verify(cartItemRepository, never()).deleteByIdAndCartId(anyLong(), anyLong());
    }

    @Test
    @DisplayName("removeItem khóa giỏ ACTIVE và xóa đúng item của tài khoản")
    @Tag("smoke")
    void removeItem_ownedItem_deletesAndUpdatesCart() {
        AccountEntity student = account(5L);
        ShoppingCartEntity cart = cart(20L, student);
        when(accountRepository.lockByEmail("student@example.test")).thenReturn(Optional.of(student));
        when(cartRepository.lockActiveByAccountId(5L, PageRequest.of(0, 1))).thenReturn(List.of(cart));
        when(cartItemRepository.deleteByIdAndCartId(15L, 20L)).thenReturn(1L);

        assertTrue(cartService.removeItem(15L, "student@example.test"));
        verify(cartRepository).save(cart);
    }

    private static AccountEntity account(long id) {
        AccountEntity entity = new AccountEntity();
        entity.setId(id);
        return entity;
    }

    private static ShoppingCartEntity cart(long id, AccountEntity account) {
        ShoppingCartEntity entity = new ShoppingCartEntity();
        entity.setId(id);
        entity.setAccount(account);
        return entity;
    }

    private static ShoppingCartItemEntity cartItemEntity(long id, int pkgId, String name, BigDecimal price) {
        CategoryEntity cat = new CategoryEntity();
        cat.setId(1);
        cat.setCode("career");
        cat.setActive(true);
        cat.upsertTranslation("vi", "Nghề nghiệp", "");

        ConsultantEntity con = new ConsultantEntity();
        con.setId(pkgId);
        con.setFullName("CV " + pkgId);
        con.setActive(true);

        PackageEntity pkg = new PackageEntity();
        pkg.setId(pkgId);
        pkg.setCode("pkg-" + pkgId);
        pkg.setCategory(cat);
        pkg.setConsultant(con);
        pkg.setPrice(price);
        pkg.setDurationMinutes(60);
        pkg.setImageUrl("/images/career.svg");
        pkg.setActive(true);
        pkg.upsertTranslation("vi", name, "");

        ShoppingCartItemEntity item = new ShoppingCartItemEntity();
        item.setId(id);
        item.setConsultationPackage(pkg);
        return item;
    }
}
