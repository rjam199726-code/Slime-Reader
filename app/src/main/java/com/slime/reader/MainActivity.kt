package com.slime.reader

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Book(val name: String, val uri: Uri, val format: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SlimeReaderApp() }
    }
}

@Composable
fun SlimeReaderApp() {
    var books by remember { mutableStateOf(listOf<Book>()) }
    var query by remember { mutableStateOf("") }
    var grid by remember { mutableStateOf(true) }
    var dark by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Book?>(null) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val name = it.lastPathSegment?.substringAfterLast('/') ?: "Imported book"
            val ext = name.substringAfterLast('.', "").lowercase()
            val format = ext.uppercase()
            if (ext in listOf("epub", "pdf", "txt")) {
                books = (books + Book(name, it, format)).distinctBy { b -> b.uri }
            }
        }
    }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFE89AB5),
        background = androidx.compose.ui.graphics.Color(0xFF151316),
        surface = androidx.compose.ui.graphics.Color(0xFF211D22)
    ) else lightColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFFB9577B),
        background = androidx.compose.ui.graphics.Color(0xFFFFFBFC),
        surface = androidx.compose.ui.graphics.Color(0xFFFFF7F9)
    )) {
        Surface(Modifier.fillMaxSize()) {
            if (selected != null) {
                Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    IconButton(onClick = { selected = null }) { Icon(Icons.Default.ArrowBack, "Back") }
                    Text(selected!!.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Reader integration is the next milestone.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("This alpha currently imports and catalogs EPUB/PDF/TXT files. Actual document rendering, annotations, drawing and translation are not implemented yet.")
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("SLIME READER", fontSize = 12.sp, letterSpacing = 2.sp, color = MaterialTheme.colorScheme.primary)
                            Text("Your library.", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { dark = !dark }) {
                            Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Toggle theme")
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your books") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${books.size} books", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        IconButton(onClick = { grid = !grid }) {
                            Icon(if (grid) Icons.Default.ViewList else Icons.Default.GridView, "Change layout")
                        }
                        Button(onClick = { picker.launch(arrayOf("application/epub+zip", "application/pdf", "text/plain", "*/*")) }) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    val shown = books.filter { it.name.contains(query, ignoreCase = true) }
                    if (shown.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("📚", fontSize = 48.sp)
                                Text(if (books.isEmpty()) "Your shelf is waiting." else "No matching books.", fontWeight = FontWeight.SemiBold)
                                Text("Import an EPUB, PDF or TXT file to get started.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (grid) {
                        LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shown) { book -> BookCard(book) { selected = book } }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                            items(shown) { book ->
                                ListItem(
                                    headlineContent = { Text(book.name, maxLines = 2) },
                                    supportingContent = { Text(book.format) },
                                    leadingContent = { BookCover(book.format) },
                                    modifier = Modifier.clickable { selected = book }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BookCard(book: Book, onClick: () -> Unit) {
    Card(onClick = onClick, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            BookCover(book.format, Modifier.fillMaxWidth().height(150.dp))
            Spacer(Modifier.height(10.dp))
            Text(book.name, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text(book.format, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
    }
}

@Composable
fun BookCover(format: String, modifier: Modifier = Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = .13f), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("📖", fontSize = 34.sp)
            Text(format, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
}
