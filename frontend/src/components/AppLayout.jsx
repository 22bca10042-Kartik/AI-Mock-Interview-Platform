import Navbar from "./Navbar";
import Footer from "./Footer";

function AppLayout({ children, wide = false }) {
  return (
    <div className="app-layout">
      <Navbar />
      <main className="app-main">
        <div className={wide ? "container container-wide" : "container"}>
          {children}
        </div>
      </main>
      <Footer />
    </div>
  );
}

export default AppLayout;
