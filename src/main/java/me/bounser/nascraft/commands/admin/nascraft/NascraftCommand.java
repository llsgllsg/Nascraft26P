package me.bounser.nascraft.commands.admin.nascraft;

import me.bounser.nascraft.Nascraft;
import me.bounser.nascraft.commands.Command;
import me.bounser.nascraft.commands.admin.marketeditor.overview.MarketEditorManager;
import me.bounser.nascraft.commands.onebot.LinkQQCommand;
import me.bounser.nascraft.config.Config;
import me.bounser.nascraft.config.lang.Lang;
import me.bounser.nascraft.config.lang.Message;
import me.bounser.nascraft.database.BaseDatabase;
import me.bounser.nascraft.database.Database;
import me.bounser.nascraft.database.DatabaseManager;
import me.bounser.nascraft.database.DatabaseMigrator;
import me.bounser.nascraft.database.mysql.MySQL;
import me.bounser.nascraft.database.mysql.MysqlDialect;
import me.bounser.nascraft.database.sqlite.SqliteDatabase;
import me.bounser.nascraft.scheduler.FoliaScheduler;
import me.bounser.nascraft.formatter.Formatter;
import me.bounser.nascraft.formatter.Style;
import me.bounser.nascraft.managers.DebtManager;
import me.bounser.nascraft.managers.currencies.CurrenciesManager;
import me.bounser.nascraft.managers.currencies.Currency;
import me.bounser.nascraft.market.MarketManager;
import me.bounser.nascraft.market.unit.Item;
import me.bounser.nascraft.onebot.OneBotBridge;
import me.bounser.nascraft.qqofficial.QqOfficialBridge;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.util.StringUtil;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

public class NascraftCommand extends Command {

    private final List<String> arguments = Arrays.asList("reload", "edit", "stop", "resume", "info", "save", "logs", "forgivedebt", "migrate");

    private final List<String> tradesArguments = Arrays.asList("<player nick or uuid>", "<item>", "global");

    public NascraftCommand() {
        super(
                "nascraft",
                new String[]{Config.getInstance().getCommandAlias("nascraft")},
                "Admin command",
                "nascraft.admin"
                );
    }

    @Override
    public void execute(CommandSender sender, String[] args) {

        if (sender instanceof Player && !sender.hasPermission("nascraft.admin")) {
            Lang.get().message((Player) sender, Message.NO_PERMISSION);
            return;
        }

        String syntaxError = ChatColor.DARK_PURPLE + "[NC] " +ChatColor.RED + "Wrong syntax. Available arguments: \n";

        for (String argument : arguments.subList(0, arguments.size()-2))
            syntaxError += argument + " | ";

        syntaxError += arguments.get(arguments.size() - 1);

        if (args.length == 0) {
            sender.sendMessage(syntaxError);
            return;
        }

        switch(args[0].toLowerCase()){

            case "save":
                DatabaseManager.get().getDatabase().saveEverything();
                sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Data saved.");
                break;

            case "logs":

                if (args.length != 2) {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " +ChatColor.RED + "Wrong syntax. Available arguments for /nascraft logs: global, <item>, <player nick or uuid>");
                    return;
                }

                if (!(sender instanceof Player)) {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " +ChatColor.RED + "That command can only be used in-game.");
                    return;
                }

                Player playerLog = (Player) sender;

                if (args[1].equalsIgnoreCase("global")) {

                    playerLog.setMetadata("NascraftLogInventory", new FixedMetadataValue(Nascraft.getInstance(),"global"));
                    playerLog.setMetadata("NascraftLogInventoryPage", new FixedMetadataValue(Nascraft.getInstance(), 0));
                    NascraftLogListener.createTradePage(playerLog, null, null);

                } else {

                    Item item = MarketManager.getInstance().getItem(args[1].toLowerCase());

                    if (item != null) {
                        playerLog.setMetadata("NascraftLogInventory", new FixedMetadataValue(Nascraft.getInstance(), "item-" + item.getIdentifier()));
                        playerLog.setMetadata("NascraftLogInventoryPage", new FixedMetadataValue(Nascraft.getInstance(), 0));
                        NascraftLogListener.createTradePage(playerLog, item, null);
                    } else {
                        Player player = Bukkit.getPlayer(args[1]);

                        if (player == null) {

                            if (isValidUUID(args[1])) {

                                playerLog.setMetadata("NascraftLogInventory", new FixedMetadataValue(Nascraft.getInstance(), "uuid-" + args[1]));
                                playerLog.setMetadata("NascraftLogInventoryPage", new FixedMetadataValue(Nascraft.getInstance(), 0));
                                NascraftLogListener.createTradePage(playerLog, null, UUID.fromString(args[1]));
                                break;
                            }

                            sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " +ChatColor.RED + "Argument not identified.");
                            return;
                        } else {

                            playerLog.setMetadata("NascraftLogInventory", new FixedMetadataValue(Nascraft.getInstance(), "uuid-" + player.getUniqueId()));
                            playerLog.setMetadata("NascraftLogInventoryPage", new FixedMetadataValue(Nascraft.getInstance(), 0));
                            NascraftLogListener.createTradePage(playerLog, null, player.getUniqueId());

                        }
                    }
                }
                break;

            case "info":

                Currency currency = CurrenciesManager.getInstance().getDefaultCurrency();

                String msg = "\n<color:#9985ff>● All time inflation: <color:#57ffa0>" + Formatter.roundToDecimals(MarketManager.getInstance().getConsumerPriceIndex()-100, 3) + "%</color>\n\n"
                        + "● All outstanding debt: " + Formatter.format(currency, DatabaseManager.get().getDatabase().getAllOutstandingDebt(), Style.ROUND_BASIC) + " (" + DatabaseManager.get().getDatabase().getUUIDAndDebt().keySet().size()  + " debtors)\n"
                        + "● All interests collected: " + Formatter.format(currency, DatabaseManager.get().getDatabase().getAllInterestsPaid(), Style.ROUND_BASIC) + "\n\n"
                        + "● All taxes collected: " + Formatter.format(currency, Math.abs(DatabaseManager.get().getDatabase().getAllTaxesCollected()), Style.ROUND_BASIC) + "</color>\n";

                Lang.get().message((Player) sender, msg);

                break;

            case "stop":
                if(MarketManager.getInstance().getActive()) {
                    MarketManager.getInstance().stop();
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Shop stopped. Resume it with /nascraft resume.");
                } else {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Shop is already stopped!");
                }
                break;

            case "resume":
                if(!MarketManager.getInstance().getActive()) {
                    MarketManager.getInstance().resume();
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Shop resumed.");
                } else {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Shop is already active!");
                }
                break;

            case "reload":
                sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Reloading...");

                Config.getInstance().reload();

                Lang.get().reload();

                sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Lang reloaded. Using: " + Config.getInstance().getSelectedLanguage());

                reloadBridges(sender);

                sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "Reloaded! " +
                        MarketManager.getInstance().getAllItems().size() + " items (" +
                        MarketManager.getInstance().getAllParentItems().size() + " parents and " + (MarketManager.getInstance().getAllItems().size() - MarketManager.getInstance().getAllParentItems().size()) +
                        " childs) within " + Config.getInstance().getCategories().size() + " categories.");

                break;

            case "edit":

                if (sender instanceof Player) { MarketEditorManager.getInstance().startEditing((Player) sender); }
                else Nascraft.getInstance().getLogger().info(ChatColor.RED  + "Command not available through console.");
                break;

            case "forgivedebt":

                if (args.length != 3) {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.RED  + "Wrong usage. /nascraft forgivedebt <player name> <all/amount>");
                    break;
                }

                Player player = Bukkit.getPlayer(args[1]);

                if (player == null) {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.RED  + "Player not found");
                    break;
                }

                if (args[2] == null || args[2].isEmpty()) {
                    sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.RED  + "Invalid amount");
                    break;
                }

                double debt = 0;
                double playerDebt = DebtManager.getInstance().getDebtOfPlayer(player.getUniqueId());

                try {
                    debt = Double.parseDouble(args[2]);
                } catch (NumberFormatException e) {
                    if (args[2].equalsIgnoreCase("all")) {
                        debt = playerDebt;
                    } else {
                        sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.RED  + "Invalid amount");
                    }
                }

                DebtManager.getInstance().decreaseDebt(player.getUniqueId(), debt);
                String msgDebt = "\n<color:#9985ff>You have forgiven: " + Formatter.format(CurrenciesManager.getInstance().getDefaultCurrency(), debt, Style.ROUND_BASIC) + " of debt for the player <b>" + player.getName() +"</b>.\n"
                        + "The player has now a debt of " + Formatter.format(CurrenciesManager.getInstance().getDefaultCurrency(), DebtManager.getInstance().getDebtOfPlayer(player.getUniqueId()), Style.ROUND_BASIC) + "\n";

                Lang.get().message((Player) sender, msgDebt);

                break;

            case "migrate":
                handleMigrate(sender, args);
                break;

            default:
                sender.sendMessage(syntaxError);
        }
    }

    private void handleMigrate(CommandSender sender, String[] args) {

        String prefix = ChatColor.DARK_PURPLE + "[NC] ";

        if (args.length != 2 || !args[1].equalsIgnoreCase("mysql")) {
            sender.sendMessage(prefix + ChatColor.RED + "Usage: /nascraft migrate mysql - copies the current SQLite database into the MySQL configured in config.yml.");
            return;
        }

        Database current = DatabaseManager.get().getDatabase();
        if (!(current instanceof SqliteDatabase)) {
            sender.sendMessage(prefix + ChatColor.RED + "Migration source must be SQLite (current database.type is not SQLite).");
            return;
        }

        sender.sendMessage(prefix + ChatColor.GRAY + "Migrating SQLite -> MySQL in the background. Tip: run /nascraft stop first for a clean copy. Watch the console for progress.");

        final BaseDatabase source = (BaseDatabase) current;
        FoliaScheduler.runAsync(Nascraft.getInstance(), () -> {
            Config c = Config.getInstance();
            MySQL target = new MySQL(c.getHost(), c.getPort(), c.getDatabase(), c.getUser(), c.getPassword());
            try {
                target.connect(); // builds the MySQL schema
                int rows;
                try (Connection s = source.getConnection(); Connection d = target.getConnection()) {
                    d.setAutoCommit(false);
                    rows = DatabaseMigrator.copyAll(s, d, new MysqlDialect());
                    d.commit();
                }
                Nascraft.getInstance().getLogger().info("[Migrate] Done - " + rows + " row(s) copied to MySQL. Set database.type: MySQL and restart.");
            } catch (Exception e) {
                Nascraft.getInstance().getLogger().log(Level.WARNING, "[Migrate] Failed: " + e.getMessage(), e);
            } finally {
                target.close();
            }
        });
    }

    /**
     * Re-creates the QQ bridges so {@code /nascraft reload} also applies changes to
     * {@code onebot.enabled} and {@code qq-official.enabled} without restarting the server.
     *
     * <p>The bridges only start their gateway/Webhook connections when they are created, so a
     * plain config reload would otherwise leave a stale connection (or no connection at all).</p>
     */
    private static void reloadBridges(CommandSender sender) {
        Config config = Config.getInstance();

        OneBotBridge.disable();
        QqOfficialBridge.disable();

        boolean oneBot = config.getOneBotEnabled();
        boolean qqOfficial = config.getQqOfficialEnabled();

        if (oneBot) OneBotBridge.enable();
        if (qqOfficial) QqOfficialBridge.enable();

        if ((oneBot || qqOfficial) && config.isCommandEnabled("linkqq")) {
            LinkQQCommand.ensureRegistered();
        }

        sender.sendMessage(ChatColor.DARK_PURPLE + "[NC] " + ChatColor.GRAY + "QQ bridges: OneBot "
                + (oneBot ? "reconnected" : "disabled") + ", QQ official "
                + (qqOfficial ? "reconnected" : "disabled") + ".");
    }

    public static boolean isValidUUID(String uuidString) {
        try {
            UUID uuid = UUID.fromString(uuidString);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, String[] args) {
        if (args.length > 1) {
            if (args[0].equalsIgnoreCase("logs"))
                return StringUtil.copyPartialMatches(args[1], tradesArguments, new ArrayList<>());

            if (args[0].equalsIgnoreCase("forgivedebt")) {

                if (args.length == 3) {

                    Player player = Bukkit.getPlayer(args[1]);

                    if (player == null) return Arrays.asList("Invalid player");

                    return Arrays.asList("all", String.valueOf(Formatter.roundToDecimals(DebtManager.getInstance().getDebtOfPlayer(player.getUniqueId()), CurrenciesManager.getInstance().getDefaultCurrency().getDecimalPrecission())));

                } else {

                    List<String> playerNames = new ArrayList<>();

                    for (Player player : Bukkit.getOnlinePlayers()) {
                        playerNames.add(player.getName());
                    }

                    return StringUtil.copyPartialMatches(args[1], playerNames, new ArrayList<>());
                }
            }
        }

        return StringUtil.copyPartialMatches(args[0], arguments, new ArrayList<>());
    }
}
