import { useState } from "react";
import { login } from "../services/authService";

function Login() {

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  const handleSubmit = async () => {

    try {

      const res = await login({
        email,
        password
      });

      if (
        res.data === "User not found" ||
        res.data === "Invalid Password"
      ) {
        alert(res.data);
        return;
      }

      localStorage.setItem(
        "token",
        res.data
      );

      alert("Login Successful");

    } catch (error) {

      console.log(error.response.data);

      if (typeof error.response.data === "object") {

        const messages = Object.values(
          error.response.data
        );

        alert(messages.join("\n"));

      } else {

        alert(error.response.data);
      }
    }
  };

  return (
    <div className="container">
      <h1>Login</h1>

      <input
        type="email"
        placeholder="Email"
        value={email}
        onChange={(e) =>
          setEmail(e.target.value)
        }
      />

      <input
        type="password"
        placeholder="Password"
        value={password}
        onChange={(e) =>
          setPassword(e.target.value)
        }
      />

      <button onClick={handleSubmit}>
        Login
      </button>

    </div>
  );
}

export default Login;