package com.tailorcards.api.buylistchat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.FileSystemResource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Which AI model each selling feature uses")
class BuylistModelSettingsTest {

    @Test
    @DisplayName("The chat runs on the evaluated model; photos and pasted lists keep the general one")
    void defaults() throws Exception {
        BuylistChatProperties settings = load(Map.of());
        assertThat(settings.getModel()).isEqualTo("claude-haiku-5-5");
        assertThat(settings.getReadingModel()).isEqualTo("claude-haiku-4-5-20251001");
        assertThat(settings.getLimits().getMaxToolRounds()).isEqualTo(8);
    }

    @Test
    @DisplayName("The evaluation tests the same settings the site runs with")
    void classDefaultsMatchTheConfigFile() throws Exception {
        BuylistChatProperties site = load(Map.of());
        BuylistChatProperties evaluation = new BuylistChatProperties();
        assertThat(evaluation.getModel()).isEqualTo(site.getModel());
        assertThat(evaluation.getMaxTokens()).isEqualTo(site.getMaxTokens());
        assertThat(evaluation.getLimits().getMaxToolRounds()).isEqualTo(site.getLimits().getMaxToolRounds());
    }

    @Test
    @DisplayName("Each model can be changed on its own")
    void overrides() throws Exception {
        BuylistChatProperties settings = load(Map.of("ANTHROPIC_MODEL", "general", "BUYLIST_CHAT_MODEL", "chat"));
        assertThat(settings.getModel()).isEqualTo("chat");
        assertThat(settings.getReadingModel()).isEqualTo("general");
    }

    /** Reads the real application.yaml, without this computer's environment variables. */
    private static BuylistChatProperties load(Map<String, Object> variables) throws Exception {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().forEach(source -> environment.getPropertySources().remove(source.getName()));
        environment.getPropertySources().addFirst(new MapPropertySource("variables", variables));
        new YamlPropertySourceLoader().load("site", new FileSystemResource("src/main/resources/application.yaml"))
                .forEach(environment.getPropertySources()::addLast);
        return Binder.get(environment).bind("app.buylist-chat", BuylistChatProperties.class).get();
    }
}
