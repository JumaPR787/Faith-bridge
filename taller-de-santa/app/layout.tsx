import type { Metadata, Viewport } from "next";
import "@fontsource/playfair-display/400.css";
import "@fontsource/playfair-display/700.css";
import "@fontsource/playfair-display/400-italic.css";
import "@fontsource/playfair-display/700-italic.css";
import "@fontsource-variable/inter";
import "./globals.css";
import { ProjectProvider } from "@/lib/store";
import { Snow } from "@/components/Snow";

export const metadata: Metadata = {
  title: "Taller de Santa — Videos navideños personalizados",
  description:
    "Crea en minutos un video donde Santa saluda a tus hijos por su nombre, muestra sus fotos en marcos dorados y les da una pista secreta de sus regalos.",
};

export const viewport: Viewport = { themeColor: "#24130a" };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="es">
      <body>
        <Snow />
        <ProjectProvider>
          <div className="relative z-10">{children}</div>
        </ProjectProvider>
      </body>
    </html>
  );
}
