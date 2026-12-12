package dev.busato.lupus.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Pages of the React app (frontend, bundled in static/ by the production build): a direct load or refresh of a
 * client-side route gets index.html, then react-router renders the page. Same paths as App.tsx; "/" is Spring's welcome page.
 */
@Controller
public class PageController {

  @GetMapping({"/login", "/signup", "/rules", "/village/**", "/habitant/**"})
  public String page() {
    return "forward:/index.html";
  }
}
