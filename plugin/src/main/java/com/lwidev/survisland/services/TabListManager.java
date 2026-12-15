package com.lwidev.survisland.services;

import com.google.gson.*;
import com.lwidev.survisland.Survisland;
import com.lwidev.survisland.api.utils.Shutdownable;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.logging.Level;

public class TabListManager implements Shutdownable {

    private final Survisland plugin;
    private final AfkManager afkManager;
    private BukkitTask refreshTask;

    public TabListManager(Survisland plugin, AfkManager afkManager) {
        this.plugin = plugin;
        this.afkManager = afkManager;
        launchRefreshLoop();
    }

    @Override
    public void shutdown() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
    }

    /**
     * Force la mise à jour immédiate du tab list name d'un joueur. À appeler après une action
     * qui doit être visible instantanément (ex : depuis le menu) ; sinon la boucle périodique
     * s'en charge en moins d'une seconde.
     * @param player joueur concerné
     */
    public void refresh(Player player) {
        if (afkManager.isAfk(player)) {
            player.playerListName(buildTeamAfk(player));
        } else {
            player.playerListName(buildTeamAwareName(player));
        }
    }

    private Component buildTeamAwareName(Player player) {
        Team team = player.getScoreboard().getEntryTeam(player.getName());
        if (team == null) {
            return Component.text(player.getName());
        }
        return Component.empty()
                .append(team.prefix())
                .append(Component.text(player.getName()).color(team.hasColor() ? team.color() : NamedTextColor.WHITE))
                .append(team.suffix());
    }

    /**
     * Création d'une team pour ceux AFK ou utilisation de la même team si elle existe déjà
     *
     * @param player Joueur nouvellement afk
     * @return Component
     */
    private Component buildTeamAfk(Player player){

        Team team = player.getScoreboard().getEntryTeam(player.getName());
        if (team == null) {
            return Component.text(player.getName());
        }

        boolean isSave = AddPlayerAfkInFile(player, team);
        if (!isSave)
            return Component.text(player.getName());

        String nameNewTeam = team.getName() + "_afk";
        Scoreboard scoreboard = player.getScoreboard();
        Team newTeam = scoreboard.getTeam(nameNewTeam);
        if (newTeam == null) {
            newTeam = scoreboard.registerNewTeam(nameNewTeam);

            NamedTextColor color = team.color() instanceof NamedTextColor named
                    ? named
                    : NamedTextColor.GRAY;

            newTeam.color(team.hasColor() ? color : NamedTextColor.GRAY);
            newTeam.prefix(Component.text("\uD83D\uDCA4 ", team.hasColor() ? team.color() : NamedTextColor.GRAY));
        }

        return  Component.empty()
                .append(newTeam.prefix())
                .append(Component.text(player.getName()).color(newTeam.hasColor() ? newTeam.color() : NamedTextColor.GRAY))
                .append(newTeam.suffix());
    }

    private void launchRefreshLoop() {
        refreshTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> Bukkit.getOnlinePlayers().forEach(this::refresh), 0L, 20L); // ~1s
    }


    /**
     * Sauvegarde du nom du joueur avec sa team
     *
     * @param player Joueur afk
     * @param team Team du joueur afk
     * @return True si réussite
     */
    private boolean AddPlayerAfkInFile(Player player, Team team) {
        String filename = plugin.getConfig().getString("afk.filename-afk");
        File file = new File(plugin.getDataFolder(), filename);
        Gson gson = new GsonBuilder().setPrettyPrinting().create();

        JsonObject json;

        if (file.exists()) {
            try (FileReader reader = new FileReader(file)) {
                json = JsonParser.parseReader(reader).getAsJsonObject();
            }
            catch (IOException e){
                plugin.getLogger().log(Level.WARNING, "Error on TabListManager to read file" + e.getMessage(), e.getCause());
                return false;
            }
        } else {
            json = new JsonObject();
        }

        json.addProperty(player.getName(), team.getName());

        try (FileWriter writer = new FileWriter(file)){
            gson.toJson(json, writer);
        } catch (JsonIOException | IOException e) {
            plugin.getLogger().log(Level.WARNING, "Error on TabListManager to add player in file" + e.getMessage(), e.getCause());
            return false;
        }
        return true;
    }
}