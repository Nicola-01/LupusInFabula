package dev.busato.lupus.websocket;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Maps the plain WebSocket endpoint {@code /gameWS/{publicId}} to {@link GameSocketHandler}. */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketConfigurer {

  private final GameSocketHandler gameSocketHandler;

  @Override
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
    // shortcut: same origin only; the Vite dev server (another port) needs setAllowedOriginPatterns, add it at step 8 if needed
    registry.addHandler(gameSocketHandler, "/gameWS/*");
  }
}
