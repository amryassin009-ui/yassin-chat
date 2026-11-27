let myUsername = "";
let activeFriend = "";
let friends = JSON.parse(localStorage.getItem("friends") || "[]");

const loginScreen = document.getElementById("loginScreen");
const mainScreen = document.getElementById("mainScreen");

const nameInput = document.getElementById("name");
const usernameInput = document.getElementById("username");
const passwordInput = document.getElementById("password");

const loginMessage = document.getElementById("loginMessage");
const friendsList = document.getElementById("friendsList");
const messagesBox = document.getElementById("messages");

async function request(url, method = "GET", data = null) {

    let options = {
        method: method,
        credentials: "same-origin",
        headers: {}
    };

    if (data) {
        options.headers["Content-Type"] = "application/json";
        options.body = JSON.stringify(data);
    }

    let response = await fetch(url, options);
    let result = await response.json();

    if (!response.ok) {
        throw new Error(result.error || "حدث خطأ");
    }

    return result;
}


// Register

document.getElementById("registerButton").onclick = async function () {

    try {

        let result = await request("/api/register", "POST", {
            name: nameInput.value,
            username: usernameInput.value,
            password: passwordInput.value
        });

        loginMessage.textContent = result.message;

        await login();

    } catch (error) {

        loginMessage.textContent = error.message;

    }
};


// Login

document.getElementById("loginButton").onclick = login;

async function login() {

    try {

        let result = await request("/api/login", "POST", {
            username: usernameInput.value,
            password: passwordInput.value
        });

        myUsername = result.username;

        loginScreen.style.display = "none";
        mainScreen.style.display = "flex";

        await loadFriends();

    } catch (error) {

        loginMessage.textContent = error.message;

    }
}


// Add Friend

document.getElementById("addFriendButton").onclick = async function () {

    let search = prompt("اكتب اسم المستخدم الذي تريد إضافته:");

    if (!search) return;

    try {

        let users = await request(
            "/api/users?search=" + encodeURIComponent(search)
        );

        if (users.length === 0) {
            alert("لم يتم العثور على المستخدم");
            return;
        }

        let user = users.find(function (item) {
            return item.username === search.toLowerCase();
        });

        if (!user) {
            alert("اكتب اسم المستخدم بالكامل");
            return;
        }

        if (!friends.includes(user.username)) {
            friends.push(user.username);
            saveFriends();
        }

        loadFriends();
        openChat(user.username, user.name);

    } catch (error) {

        alert(error.message);

    }
};


// Save Friends

function saveFriends() {

    localStorage.setItem("friends", JSON.stringify(friends));

}


// Load Friends

async function loadFriends() {

    friendsList.innerHTML = "";

    if (friends.length === 0) {
        friendsList.innerHTML = "<p>أضف أصدقاء لبدء المحادثة</p>";
        return;
    }

    for (let username of friends) {

        try {

            let users = await request(
                "/api/users?search=" + encodeURIComponent(username)
            );

            let user = users.find(function (item) {
                return item.username === username;
            });

            if (!user) continue;

            let item = document.createElement("div");

            item.className = "friend";
            item.textContent = user.name + " @" + user.username;

            item.onclick = function () {
                openChat(user.username, user.name);
            };

            friendsList.appendChild(item);

        } catch (error) {

            console.log(error.message);

        }

    }

}


// Open Chat

async function openChat(username, name) {

    activeFriend = username;

    document.getElementById("friendName").textContent = name;

    document.getElementById("friendStatus").textContent =
        "@" + username;

    await loadMessages();

}


// Load Messages

async function loadMessages() {

    if (!activeFriend) return;

    try {

        let messages = await request(
            "/api/messages?with=" + encodeURIComponent(activeFriend)
        );

        messagesBox.innerHTML = "";

        for (let message of messages) {

            let item = document.createElement("div");

            item.className = "message";

            if (message.sender === myUsername) {
                item.classList.add("my-message");
            }

            item.textContent = message.content;

            messagesBox.appendChild(item);

        }

        messagesBox.scrollTop = messagesBox.scrollHeight;

    } catch (error) {

        console.log(error.message);

    }

}


// Send Message

async function sendMessage() {

    let input = document.getElementById("messageInput");

    let content = input.value.trim();

    if (!activeFriend) {
        alert("اختار صديق الأول");
        return;
    }

    if (!content) return;

    try {

        await request("/api/messages", "POST", {
            receiver: activeFriend,
            content: content
        });

        input.value = "";

        await loadMessages();

    } catch (error) {

        alert(error.message);

    }

}

document.getElementById("sendButton").onclick = sendMessage;

document.getElementById("messageInput").addEventListener(
    "keydown",
    function (event) {

        if (event.key === "Enter") {
            sendMessage();
        }

    }
);


// Refresh Messages

setInterval(function () {

    if (activeFriend) {
        loadMessages();
    }

}, 3000);


// Voice and Image

document.getElementById("voiceButton").onclick = function () {
    alert("تسجيل الرسائل الصوتية هيتضاف في المرحلة القادمة.");
};

document.getElementById("imageButton").onclick = function () {
    alert("إرسال الصور هيتضاف في المرحلة القادمة.");
};


// Calls

document.getElementById("audioCallButton").onclick = function () {
    alert("المكالمات الصوتية لم يتم تفعيلها بعد.");
};

document.getElementById("videoCallButton").onclick = function () {
    alert("مكالمات الفيديو لم يتم تفعيلها بعد.");
};

document.getElementById("endCallButton").onclick = function () {
    document.getElementById("callWindow").style.display = "none";
};


// Check Existing Session

async function checkSession() {

    try {

        let result = await request("/api/me");

        myUsername = result.username;

        loginScreen.style.display = "none";
        mainScreen.style.display = "flex";

        await loadFriends();

    } catch (error) {

        loginScreen.style.display = "flex";
        mainScreen.style.display = "none";

    }

}

checkSession();
