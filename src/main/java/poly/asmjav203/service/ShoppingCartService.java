package poly.asmjav203.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import poly.asmjav203.entity.AccountEntity;
import poly.asmjav203.entity.PackageEntity;
import poly.asmjav203.entity.ShoppingCartEntity;
import poly.asmjav203.entity.ShoppingCartItemEntity;
import poly.asmjav203.model.CartItem;
import poly.asmjav203.model.CartView;
import poly.asmjav203.repository.AccountRepository;
import poly.asmjav203.repository.PackageRepository;
import poly.asmjav203.repository.ShoppingCartItemRepository;
import poly.asmjav203.repository.ShoppingCartRepository;
import poly.asmjav203.support.Languages;

@Service
public class ShoppingCartService {
    private final AccountRepository accountRepository;
    private final ShoppingCartRepository cartRepository;
    private final ShoppingCartItemRepository cartItemRepository;
    private final PackageRepository packageRepository;

    public ShoppingCartService(
            AccountRepository accountRepository,
            ShoppingCartRepository cartRepository,
            ShoppingCartItemRepository cartItemRepository,
            PackageRepository packageRepository) {
        this.accountRepository = accountRepository;
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.packageRepository = packageRepository;
    }

    @Transactional(readOnly = true)
    public CartView findCart(String accountEmail) {
        Optional<ShoppingCartEntity> cart = cartRepository
                .findFirstByAccountEmailAndStatusOrderByUpdatedAtDescIdDesc(
                        accountEmail, ShoppingCartEntity.STATUS_ACTIVE);
        if (cart.isEmpty()) {
            return new CartView(null, List.of(), BigDecimal.ZERO);
        }
        String language = Languages.current();
        List<CartItem> items = cartItemRepository.findByCartIdOrderByAddedAtAscIdAsc(cart.get().getId()).stream()
                .map(entity -> CatalogMapper.toCartItem(entity, language))
                .toList();
        BigDecimal total = items.stream()
                .map(CartItem::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartView(cart.get().getId(), items, total);
    }

    @Transactional
    public AddResult addPackage(int packageId, String accountEmail) {
        AccountEntity account = accountRepository.lockByEmail(accountEmail)
                .orElseThrow(() -> new IllegalStateException("The signed-in account no longer exists."));
        Optional<PackageEntity> bookablePackage = packageRepository
                .findByIdAndActiveTrueAndCategoryActiveTrueAndConsultantActiveTrue(packageId);
        if (bookablePackage.isEmpty()) {
            return AddResult.UNAVAILABLE;
        }

        ShoppingCartEntity cart = getOrCreateActiveCart(account);
        if (cartItemRepository.existsByCartIdAndConsultationPackageId(cart.getId(), packageId)) {
            return AddResult.ALREADY_PRESENT;
        }

        ShoppingCartItemEntity item = new ShoppingCartItemEntity();
        item.setCart(cart);
        item.setConsultationPackage(bookablePackage.get());
        try {
            cartItemRepository.saveAndFlush(item);
        } catch (DataIntegrityViolationException exception) {
            return AddResult.ALREADY_PRESENT;
        }

        cart.touch();
        cartRepository.save(cart);
        return AddResult.ADDED;
    }

    @Transactional
    public boolean removeItem(long itemId, String accountEmail) {
        Optional<AccountEntity> account = accountRepository.lockByEmail(accountEmail);
        if (account.isEmpty()) {
            return false;
        }
        Optional<ShoppingCartEntity> cart = lockActiveCart(account.get().getId());
        if (cart.isEmpty() || cartItemRepository.deleteByIdAndCartId(itemId, cart.get().getId()) != 1) {
            return false;
        }
        cart.get().touch();
        cartRepository.save(cart.get());
        return true;
    }

    private Optional<ShoppingCartEntity> lockActiveCart(Long accountId) {
        return cartRepository.lockActiveByAccountId(accountId, PageRequest.of(0, 1)).stream().findFirst();
    }

    private ShoppingCartEntity getOrCreateActiveCart(AccountEntity account) {
        Optional<ShoppingCartEntity> existing = lockActiveCart(account.getId());
        if (existing.isPresent()) {
            return existing.get();
        }
        ShoppingCartEntity created = new ShoppingCartEntity();
        created.setAccount(account);
        created.setStatus(ShoppingCartEntity.STATUS_ACTIVE);
        try {
            return cartRepository.saveAndFlush(created);
        } catch (DataIntegrityViolationException exception) {
            return lockActiveCart(account.getId()).orElseThrow(() -> exception);
        }
    }

    public enum AddResult {
        ADDED,
        ALREADY_PRESENT,
        UNAVAILABLE
    }
}
