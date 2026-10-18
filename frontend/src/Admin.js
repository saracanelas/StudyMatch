export async function loginAdmin(email, password) { //funçao exportada para adminLogin 
  const response = await fetch("/api/auth/login", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      email: email.trim(),
      password,
    }),
  });

  const data = await response.json();

  if (!response.ok) {
    throw new Error(data.erro || "Erro ao fazer login");
  }

  if (data.user) {
    localStorage.setItem("studymatch_user",JSON.stringify(data.user));
  }

  if (data.redirecionar) {
    window.location.href = data.redirecionar;
  }

  return data;
}