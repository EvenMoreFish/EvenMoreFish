package com.oheers.fish.economy;

import com.oheers.fish.EvenMoreFish;
import com.oheers.fish.api.Logging;
import com.oheers.fish.api.economy.EconomyType;
import com.oheers.fish.config.MainConfig;
import com.oheers.fish.messages.EMFSingleMessage;
import com.phoenixplugins.phoenixcurrencies.api.CurrenciesService;
import com.phoenixplugins.phoenixcurrencies.api.Currency;
import com.phoenixplugins.phoenixcurrencies.api.TransactionResult;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import com.phoenixplugins.phoenixcurrencies.api.PhoenixCurrenciesAPI;

import java.util.logging.Level;

// All economy transactions are handled on the main thread.
// If the plugin is written well, this shouldn't cause any lag for online players.
public class PhoenixCurrenciesEconomyType implements EconomyType {

    private CurrenciesService economy = null;
    private Currency currency = null;

    @Override
    public String getIdentifier() {
        return "PhoenixCurrencies";
    }

    @Override
    public void load() {
        if (!MainConfig.getInstance().isEconomyEnabled(this)) {
            return;
        }
        EvenMoreFish emf = EvenMoreFish.getInstance();
        emf.getLogger().log(Level.INFO, "Economy attempting to hook into PhoenixCurrencies.");
        if (!Bukkit.getPluginManager().isPluginEnabled("PhoenixCurrencies")) {
            Logging.warn("Failed to hook into PhoenixCurrencies: Plugin is not enabled.");
            return;
        }
        if (!PhoenixCurrenciesAPI.isAvailable()) {
            Logging.warn("Failed to hook into PhoenixCurrencies: Could not find API.");
            return;
        }
        String currencyName = MainConfig.getInstance().getPhoenixCurrenciesCurrency();
        if (currencyName == null) {
            Logging.warn("Failed to hook into PhoenixCurrencies: Invalid currency configured.");
            return;
        }

        this.economy = PhoenixCurrenciesAPI.get();
        this.currency = economy.getCurrency(currencyName).orElse(null);
        Logging.info("Economy hooked into PhoenixCurrencies.");
    }

    @Override
    public double getMultiplier() {
        return MainConfig.getInstance().getEconomyMultiplier(this);
    }

    @Override
    public boolean deposit(@NonNull OfflinePlayer player, double amount, boolean allowMultiplier) {
        if (!isAvailable()) {
            return false;
        }
        double finalAmount = prepareValue(amount, allowMultiplier);
        TransactionResult result = economy.deposit(
            player.getUniqueId(),
            currency.getId(),
            finalAmount,
            "EvenMoreFish Deposit"
        ).join(); // We have no other options.
        return result.isSuccess();
    }

    @Override
    public boolean withdraw(@NonNull OfflinePlayer player, double amount, boolean allowMultiplier) {
        if (!isAvailable()) {
            return false;
        }
        double finalAmount = prepareValue(amount, allowMultiplier);
        TransactionResult result = economy.withdraw(
            player.getUniqueId(),
            currency.getId(),
            finalAmount,
            "EvenMoreFish Withdraw"
        ).join(); // We have no other options.
        return result.isSuccess();
    }

    @Override
    public boolean has(@NonNull OfflinePlayer player, double amount) {
        if (!isAvailable()) {
            return false;
        }
        return economy.has(
            player.getUniqueId(),
            currency.getId(),
            amount
        ).join(); // We have no other options.
    }

    @Override
    public double get(@NonNull OfflinePlayer player) {
        if (!isAvailable()) {
            return 0;
        }
        return economy.getBalance(
            player.getUniqueId(),
            currency.getId()
        ).join(); // We have no other options.
    }

    @Override
    public double prepareValue(double value, boolean applyMultiplier) {
        if (applyMultiplier) {
            return Math.floor(value * getMultiplier());
        }
        return Math.floor(value);
    }

    @Override
    public @Nullable Component formatWorth(double totalWorth, boolean applyMultiplier) {
        if (!isAvailable()) {
            return null;
        }
        double worth = prepareValue(totalWorth, applyMultiplier);
        String worthFormatted = currency.format(worth);

        String display = MainConfig.getInstance().getEconomyDisplay(this);
        if (display == null) {
            return EMFSingleMessage.fromString(worthFormatted).getMessage();
        }
        EMFSingleMessage message = EMFSingleMessage.fromString(display);
        message.setVariable("{amount}", worthFormatted);
        message.setVariable("{raw-amount}", currency.formatCompact(worth));
        return message.getMessage();
    }

    @Override
    public boolean isAvailable() {
        return (MainConfig.getInstance().isEconomyEnabled(this) && economy != null && currency != null);
    }
    
}
