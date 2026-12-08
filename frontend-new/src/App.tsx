import { BrowserRouter, Route, Routes, useParams } from "react-router";
import { Layout } from "@/components/Layout";
import { Login } from "@/pages/Login";
import { Home } from "@/pages/Home";
import { NewGame } from "@/pages/NewGame";
import { NotFound } from "@/pages/NotFound";
import { Rules } from "@/pages/Rules";
import { Signup } from "@/pages/Signup";
import { Habitant } from "@/pages/habitant/Habitant";
import { HabitantMe } from "@/pages/habitant/HabitantMe";
import { Village } from "@/pages/village/Village";
import { SessionProvider } from "@/session";

/** Keyed by publicId: navigating to another village remounts the page, so no state of the old one survives. */
function VillageRoute() {
  const { publicId } = useParams();
  return <Village key={publicId} />;
}

export default function App() {
  return (
    <BrowserRouter>
      <SessionProvider>
        <Routes>
          <Route element={<Layout />}>
            <Route path="/" element={<Home />} />
            <Route path="/login" element={<Login />} />
            <Route path="/signup" element={<Signup />} />
            <Route path="/rules" element={<Rules />} />
            <Route path="/village/new" element={<NewGame />} />
            <Route path="/village/:publicId" element={<VillageRoute />} />
            <Route path="/habitant/me" element={<HabitantMe />} />
            <Route path="/habitant/:username" element={<Habitant />} />
            <Route path="*" element={<NotFound />} />
          </Route>
        </Routes>
      </SessionProvider>
    </BrowserRouter>
  );
}
