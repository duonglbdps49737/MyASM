-- V005: Enforce one active cart per account and one copy of each package per cart.
-- Additive/idempotent on top of V004. Existing cart rows are preserved.

SET XACT_ABORT ON;

BEGIN TRY
    BEGIN TRANSACTION;

    IF EXISTS (
        SELECT account_id
        FROM dbo.shopping_carts
        WHERE status = 'ACTIVE'
        GROUP BY account_id
        HAVING COUNT_BIG(*) > 1
    )
    BEGIN
        THROW 51001, 'V005 cannot add the active-cart index: duplicate ACTIVE carts exist for an account.', 1;
    END;

    IF EXISTS (
        SELECT cart_id, package_id
        FROM dbo.shopping_cart_items
        GROUP BY cart_id, package_id
        HAVING COUNT_BIG(*) > 1
    )
    BEGIN
        THROW 51002, 'V005 cannot add the package-uniqueness index: duplicate package items exist in a cart.', 1;
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'UX_shopping_carts_active_account'
          AND object_id = OBJECT_ID(N'dbo.shopping_carts')
    )
    BEGIN
        CREATE UNIQUE INDEX UX_shopping_carts_active_account
            ON dbo.shopping_carts(account_id)
            WHERE status = 'ACTIVE';
    END;

    IF NOT EXISTS (
        SELECT 1 FROM sys.indexes
        WHERE name = N'UX_shopping_cart_items_cart_package'
          AND object_id = OBJECT_ID(N'dbo.shopping_cart_items')
    )
    BEGIN
        CREATE UNIQUE INDEX UX_shopping_cart_items_cart_package
            ON dbo.shopping_cart_items(cart_id, package_id);
    END;

    COMMIT TRANSACTION;
END TRY
BEGIN CATCH
    IF @@TRANCOUNT > 0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
