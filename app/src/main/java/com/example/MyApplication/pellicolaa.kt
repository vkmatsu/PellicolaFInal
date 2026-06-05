package com.example.MyApplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

// ---- Constantes ----

const val API_KEY = "5027ac0a5147f4cf287ead44ea5a23cf"
const val BASE_URL = "https://api.themoviedb.org/3/"
const val IMAGE_BASE_URL = "https://image.tmdb.org/t/p/w500"

// ---- Modelos ----

data class TmdbMovie(
    val id: Int,
    val title: String,
    val overview: String,
    val poster_path: String?,
    val release_date: String,
    val genre_ids: List<Int>,
    val vote_average: Double
)

data class TmdbResponse(
    val results: List<TmdbMovie>
)

// ---- API Interface ----

interface TmdbApi {
    @GET("movie/popular")
    suspend fun getPopularMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("language") language: String = "pt-BR",
        @Query("page") page: Int = 1
    ): TmdbResponse

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("api_key") apiKey: String = API_KEY,
        @Query("query") query: String,
        @Query("language") language: String = "pt-BR"
    ): TmdbResponse
}

// ---- Retrofit Singleton ----

object RetrofitInstance {
    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(logging)
        .build()

    val api: TmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }
}

// ---- ViewModel ----

sealed class MoviesState {
    object Loading : MoviesState()
    data class Success(val movies: List<TmdbMovie>) : MoviesState()
    data class Error(val message: String) : MoviesState()
}

class MovieViewModel : ViewModel() {

    private val _movies = MutableStateFlow<MoviesState>(MoviesState.Loading)
    val movies: StateFlow<MoviesState> = _movies

    private val _searchResults = MutableStateFlow<List<TmdbMovie>>(emptyList())
    val searchResults: StateFlow<List<TmdbMovie>> = _searchResults

    init {
        loadPopularMovies()
    }

    fun loadPopularMovies() {
        viewModelScope.launch {
            _movies.value = MoviesState.Loading
            try {
                val result = RetrofitInstance.api.getPopularMovies()
                _movies.value = MoviesState.Success(result.results)
            } catch (e: Exception) {
                _movies.value = MoviesState.Error("Erro ao carregar filmes: ${e.message}")
            }
        }
    }

    fun searchMovies(query: String) {
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            try {
                val result = RetrofitInstance.api.searchMovies(query = query)
                _searchResults.value = result.results
            } catch (e: Exception) {
                _searchResults.value = emptyList()
            }
        }
    }

    fun genreName(ids: List<Int>): String {
        val map = mapOf(
            28 to "Ação", 12 to "Aventura", 16 to "Animação",
            35 to "Comédia", 80 to "Crime", 99 to "Documentário",
            18 to "Drama", 10751 to "Família", 14 to "Fantasia",
            36 to "História", 27 to "Terror", 10402 to "Música",
            9648 to "Mistério", 10749 to "Romance", 878 to "Ficção",
            10770 to "TV Movie", 53 to "Thriller", 10752 to "Guerra",
            37 to "Faroeste"
        )
        return ids.mapNotNull { map[it] }.firstOrNull() ?: "Outro"
    }
}

// ---- Activity ----

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                PellicolaApp()
            }
        }
    }
}

// ---- Cores ----

private val Background = Color(0xFF1A1C2E)
private val Purple = Color(0xFF915FF2)
private val CardColor = Color(0xFF252A3F)

// ---- App Root ----

@Composable
fun PellicolaApp(vm: MovieViewModel = viewModel()) {
    var screen by remember { mutableStateOf("login") }
    var selectedMovie by remember { mutableStateOf<TmdbMovie?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val favorites = remember { mutableStateListOf<TmdbMovie>() }

    val moviesState by vm.movies.collectAsState()
    val searchResults by vm.searchResults.collectAsState()

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        when (screen) {
            "login" -> LoginScreen { screen = "home" }

            "home" -> HomeScreen(
                moviesState = moviesState,
                onMovieClick = { selectedMovie = it; screen = "details" },
                onSearch = { query ->
                    searchQuery = query
                    vm.searchMovies(query)
                    screen = "search"
                },
                onSettings = { screen = "settings" },
                onFavorites = { screen = "favorites" },
                genreName = vm::genreName
            )

            "search" -> SearchScreen(
                query = searchQuery,
                movies = searchResults,
                onBackHome = { screen = "home" },
                onMovieClick = { selectedMovie = it; screen = "details" },
                genreName = vm::genreName
            )

            "favorites" -> FavoritesScreen(
                favorites = favorites,
                onBack = { screen = "home" },
                onMovieClick = { selectedMovie = it; screen = "details" },
                genreName = vm::genreName
            )

            "settings" -> SettingsScreen(onBack = { screen = "home" })

            "details" -> selectedMovie?.let { movie ->
                DetailScreen(
                    movie = movie,
                    isFavorite = favorites.contains(movie),
                    onToggleFavorite = {
                        if (favorites.contains(movie)) favorites.remove(movie)
                        else favorites.add(movie)
                    },
                    onBack = { screen = "home" },
                    genreName = vm::genreName
                )
            }
        }
    }
}

// ---- Componentes ----

@Composable
fun MovieCard(
    movie: TmdbMovie,
    onClick: () -> Unit,
    genreName: (List<Int>) -> String
) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .padding(end = 12.dp)
            .clickable { onClick() }
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = CardColor)
        ) {
            AsyncImage(
                model = if (movie.poster_path != null) "$IMAGE_BASE_URL${movie.poster_path}" else null,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .height(220.dp)
                    .fillMaxWidth()
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(movie.title, color = Color.White, maxLines = 1, fontWeight = FontWeight.Bold)
        Text(genreName(movie.genre_ids), color = Color.LightGray, fontSize = 12.sp)
    }
}

@Composable
fun BottomBar(currentScreen: String, onNavigate: (String) -> Unit) {
    NavigationBar(containerColor = CardColor) {
        NavigationBarItem(
            selected = currentScreen == "home",
            onClick = { onNavigate("home") },
            icon = { Icon(Icons.Default.Home, null) },
            label = { Text("Home") }
        )
        NavigationBarItem(
            selected = currentScreen == "favorites",
            onClick = { onNavigate("favorites") },
            icon = { Icon(Icons.Default.Home, null) },
            label = { Text("Favoritos") }
        )
        NavigationBarItem(
            selected = currentScreen == "settings",
            onClick = { onNavigate("settings") },
            icon = { Icon(Icons.Default.Settings, null) },
            label = { Text("Config") }
        )
    }
}

// ---- Telas ----

@Composable
fun LoginScreen(onLogin: () -> Unit) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Card(colors = CardDefaults.cardColors(containerColor = Purple)) {
                Text("🎬", modifier = Modifier.padding(16.dp), color = Color.White)
            }
            Spacer(Modifier.height(16.dp))
            Text("PELLICOLA", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("O seu cinema pessoal", color = Color.LightGray)
            Spacer(Modifier.height(40.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("E-mail") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White,
                    unfocusedLabelColor = Color.White,
                    focusedBorderColor = Purple,
                    unfocusedBorderColor = Color.Gray,
                    cursorColor = Color.White
                )
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Senha") },
                visualTransformation = PasswordVisualTransformation(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedLabelColor = Color.White,
                    unfocusedLabelColor = Color.White,
                    focusedBorderColor = Purple,
                    unfocusedBorderColor = Color.Gray,
                    cursorColor = Color.White
                )
            )
            TextButton(onClick = {}) { Text("Esqueceu sua senha?") }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Purple)
            ) { Text("ENTRAR") }
        }
    }
}

@Composable
fun HomeScreen(
    moviesState: MoviesState,
    onMovieClick: (TmdbMovie) -> Unit,
    onSearch: (String) -> Unit,
    onSettings: () -> Unit,
    onFavorites: () -> Unit,
    genreName: (List<Int>) -> String
) {
    var search by remember { mutableStateOf("") }

    Scaffold(
        bottomBar = {
            BottomBar("home") {
                when (it) {
                    "settings" -> onSettings()
                    "favorites" -> onFavorites()
                }
            }
        },
        containerColor = Background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text("Boa noite", color = Color.Gray)
            Text(
                "O que você quer assistir hoje?",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Buscar filmes...") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Purple,
                    unfocusedBorderColor = Color.Gray,
                    cursorColor = Color.White
                )
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { if (search.isNotBlank()) onSearch(search) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Purple)
            ) { Text("Buscar") }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onFavorites,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = CardColor)
            ) { Text("Favoritos") }
            Spacer(Modifier.height(20.dp))
            Text("Em Alta", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            when (moviesState) {
                is MoviesState.Loading -> Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Purple)
                }
                is MoviesState.Error -> Text(moviesState.message, color = Color.Red)
                is MoviesState.Success -> LazyRow {
                    items(moviesState.movies) { movie ->
                        MovieCard(movie, { onMovieClick(movie) }, genreName)
                    }
                }
            }
        }
    }
}

@Composable
fun SearchScreen(
    query: String,
    movies: List<TmdbMovie>,
    onBackHome: () -> Unit,
    onMovieClick: (TmdbMovie) -> Unit,
    genreName: (List<Int>) -> String
) {
    Scaffold(
        bottomBar = { BottomBar("search") { if (it == "home") onBackHome() } },
        containerColor = Background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBackHome) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                }
                Text("Pesquisa", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text("Resultado para: \"$query\"", color = Color.LightGray)
            Spacer(Modifier.height(16.dp))
            if (movies.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nenhum resultado encontrado", color = Color.LightGray)
                }
            } else {
                LazyVerticalGrid(columns = GridCells.Fixed(2)) {
                    items(movies) { movie ->
                        MovieCard(movie, { onMovieClick(movie) }, genreName)
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    favorites: List<TmdbMovie>,
    onBack: () -> Unit,
    onMovieClick: (TmdbMovie) -> Unit,
    genreName: (List<Int>) -> String
) {
    Scaffold(containerColor = Background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                }
                Text("Favoritos", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            if (favorites.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Nenhum filme favoritado", color = Color.LightGray)
                }
            } else {
                LazyVerticalGrid(columns = GridCells.Fixed(2)) {
                    items(favorites) { movie ->
                        MovieCard(movie, { onMovieClick(movie) }, genreName)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    var notifications by remember { mutableStateOf(true) }
    var autoPlay by remember { mutableStateOf(true) }
    var darkMode by remember { mutableStateOf(true) }

    Scaffold(containerColor = Background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                }
                Text("Configurações", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(24.dp))
            Card(colors = CardDefaults.cardColors(containerColor = CardColor)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Notificações", color = Color.White)
                        Switch(checked = notifications, onCheckedChange = { notifications = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Modo Escuro", color = Color.White)
                        Switch(checked = darkMode, onCheckedChange = { darkMode = it })
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Reprodução Automática", color = Color.White)
                        Switch(checked = autoPlay, onCheckedChange = { autoPlay = it })
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Card(colors = CardDefaults.cardColors(containerColor = CardColor)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Sobre o Aplicativo", color = Color.White, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("Pellicola", color = Color.LightGray)
                    Text("Versão 1.0", color = Color.LightGray)
                    Text("Aplicativo de filmes desenvolvido em Jetpack Compose.", color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
fun DetailScreen(
    movie: TmdbMovie,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    genreName: (List<Int>) -> String
) {
    Scaffold(containerColor = Background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            ) {
                AsyncImage(
                    model = if (movie.poster_path != null) "$IMAGE_BASE_URL${movie.poster_path}" else null,
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Purple.copy(alpha = 0.3f), Background)
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                ) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.White)
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp)
                ) {
                    Text(
                        movie.title,
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${movie.release_date.take(4)} • ${genreName(movie.genre_ids)}",
                        color = Color.LightGray
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text("Sinopse", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text(
                    movie.overview.ifBlank { "Sem sinopse disponível." },
                    color = Color.White,
                    lineHeight = 24.sp
                )
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Purple)
                ) { Text("▶ Assistir Agora", fontSize = 18.sp) }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isFavorite) "Remover dos Favoritos" else "Adicionar aos Favoritos")
                }
                Spacer(Modifier.height(24.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = CardColor)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Informações", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        Text("Ano: ${movie.release_date.take(4)}", color = Color.LightGray)
                        Spacer(Modifier.height(8.dp))
                        Text("Gênero: ${genreName(movie.genre_ids)}", color = Color.LightGray)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Avaliação: ${"%.1f".format(movie.vote_average)} ⭐",
                            color = Color.LightGray
                        )
                    }
                }
            }
        }
    }
}