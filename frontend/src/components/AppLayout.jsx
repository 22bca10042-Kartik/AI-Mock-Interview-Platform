import Navbar from "./Navbar";

function AppLayout({ children, wide = false }) {
  return (
    <div className="app-layout">
      <Navbar />
      <main className="app-main">
        <div className={wide ? "container container-wide" : "container"}>
          {children}
        </div>
      </main>
    </div>
  );
}

export default AppLayout;
