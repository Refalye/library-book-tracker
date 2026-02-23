import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class LibraryBookTracker {

    private static int processedLines = 0; 
    private static int searchResults  = 0; 
    private static int errorCount     = 0;  

   
    private static String errorLogPath = "errors.log";

    public static void main(String[] args) {
        File catalogFile = null;

        try {
        
            if (args.length < 2) {
               
                throw new InsufficientArgumentsException(
                        "Expected 2 arguments: <catalogFile.txt> <operationArgument>");
            }

            String catalogPath = args[0];
            if (!catalogPath.toLowerCase().endsWith(".txt")) {
                throw new InvalidFileNameException(
                        "Catalog file must end with .txt, got: " + catalogPath);
            }

            catalogFile = new File(catalogPath);
            String parentDir = catalogFile.getParent();
            errorLogPath = (parentDir != null ? parentDir + File.separator : "") + "errors.log";

            
            ensureFileExists(catalogFile);

            List<Book> books = loadCatalog(catalogFile);

            String operation = args[1];

            if (isNewBookRecord(operation)) {
              
                addBook(operation, books, catalogFile);

            } else if (isISBNSearch(operation)) {
               
                searchByISBN(operation, books);

            } else {
             
                searchByTitle(operation, books);
            }

        } catch (InsufficientArgumentsException | InvalidFileNameException e) {
            System.out.println("Error: " + e.getMessage());
            errorCount++;
         
            logOperationError(args, e);

        } catch (DuplicateISBNException e) {
            System.out.println("Error: " + e.getMessage());
            errorCount++;
           
            logOperationError(args, e);

        } catch (IOException e) {
            System.out.println("IO Error: " + e.getMessage());
            errorCount++;
            logOperationError(args, e);

        } catch (Exception e) {
            System.out.println("Unexpected error: " + e.getMessage());
            errorCount++;
            logOperationError(args, e);

        } finally {
      
            System.out.println();
            System.out.println("Number of records processed from the catalog file: " + processedLines);
            System.out.println("Number of search results (this run): " + searchResults);
            System.out.println("Number of errors encountered: " + errorCount);
            System.out.println();
            System.out.println("Thank you for using the Library Book Tracker.");
        }
    }

    //  FILE HELPERS 

    private static void ensureFileExists(File file) throws IOException {
        if (!file.exists()) {
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            file.createNewFile();
        }
    }

    // LOAD CATALOG 

    private static List<Book> loadCatalog(File catalogFile) throws IOException {
        List<Book> books = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new FileReader(catalogFile))) {
            String line;
            while ((line = reader.readLine()) != null) {
                processedLines++;                
                line = line.trim();
                if (line.isEmpty()) continue;

                try {
                    Book book = parseLine(line);
                    books.add(book);
                } catch (BookCatalogException e) {
                    errorCount++;
                    logError(line, e);          
                }
            }
        }
        return books;
    }

    // PARSE + VALIDATE

    private static Book parseLine(String line) throws BookCatalogException {
        String[] parts = line.split(":", -1); 

        if (parts.length != 4) {
            throw new MalformedBookEntryException(
                    "Expected 4 fields (Title:Author:ISBN:Copies), got " + parts.length);
        }

        String title  = parts[0].trim();
        String author = parts[1].trim();
        String isbn   = parts[2].trim();
        String copiesStr = parts[3].trim();

        if (title.isEmpty())  throw new MalformedBookEntryException("Title is empty");
        if (author.isEmpty()) throw new MalformedBookEntryException("Author is empty");
        if (!isbn.matches("\\d{13}"))
            throw new InvalidISBNException("ISBN must be exactly 13 digits, got: " + isbn);

        int copies;
        try {
            copies = Integer.parseInt(copiesStr);
        } catch (NumberFormatException e) {
            throw new MalformedBookEntryException("Copies is not an integer: " + copiesStr);
        }
        if (copies <= 0) {
            throw new MalformedBookEntryException("Copies must be > 0, got: " + copies);
        }

        return new Book(title, author, isbn, copies);
    }

    private static boolean isISBNSearch(String arg) {
        return arg != null && arg.matches("\\d{13}");
    }

    private static boolean isNewBookRecord(String arg) {
        return arg != null && arg.contains(":") && arg.split(":", -1).length == 4;
    }

    // TITLE KEYWORD SEARCH 

    private static void searchByTitle(String keyword, List<Book> books) {
        String lower = keyword.toLowerCase();
        List<Book> found = new ArrayList<>();
        for (Book b : books) {
            if (b.getTitle().toLowerCase().contains(lower)) {
                found.add(b);
            }
        }
        searchResults = found.size();

        printHeader();
        for (Book b : found) printBook(b);
        if (found.isEmpty()) {
            System.out.println("No books found matching title keyword: " + keyword);
        }
    }

    // ISBN SEARCH 

    private static void searchByISBN(String isbn, List<Book> books)
            throws DuplicateISBNException {
        List<Book> found = new ArrayList<>();
        for (Book b : books) {
            if (b.getIsbn().equals(isbn)) found.add(b);
        }

        if (found.size() > 1) {
            throw new DuplicateISBNException("More than one book found with ISBN: " + isbn);
        }

        searchResults = found.size();

        printHeader();
        if (found.isEmpty()) {
            System.out.println("No book found with ISBN: " + isbn);
        } else {
            printBook(found.get(0));
        }
    }

    // ADD BOOK 

    private static void addBook(String record, List<Book> books, File catalogFile)
            throws IOException {
        try {
            Book newBook = parseLine(record);

            books.add(newBook);
           
            books.sort(Comparator.comparing(b -> b.getTitle().toLowerCase()));

            
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(catalogFile))) {
                for (Book b : books) {
                    writer.write(b.toFileLine());
                    writer.newLine();
                }
            }

          
            printHeader();
            printBook(newBook);

            searchResults = 1;

        } catch (BookCatalogException e) {
            errorCount++;
            logError(record, e);                
            System.out.println("Error adding book: " + e.getMessage());
        }
    }

    // OUTPUT 

    private static void printHeader() {
        System.out.printf("%-30s %-20s %-15s %5s%n",
                "Title", "Author", "ISBN", "Copies");
        System.out.println("-".repeat(72));
    }

    private static void printBook(Book b) {
        System.out.printf("%-30s %-20s %-15s %5d%n",
                b.getTitle(), b.getAuthor(), b.getIsbn(), b.getCopies());
    }

    //  ERROR LOGGING 

    private static void logError(String offendingText, Exception e) {
        writeLogLine(offendingText, e);
    }

    
    private static void logOperationError(String[] args, Exception e) {
        String offending = (args == null || args.length == 0) ? "" : String.join(" | ", args);
        writeLogLine(offending, e);
    }

    private static void writeLogLine(String offendingText, Exception e) {
        String timestamp = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));

        String logLine = "[" + timestamp + "] INVALID INPUT | Offending: \""
                + (offendingText == null ? "" : offendingText) + "\" - "
                + e.getClass().getSimpleName() + ": " + e.getMessage();

        try (BufferedWriter writer = new BufferedWriter(
                new FileWriter(errorLogPath, true))) {
            writer.write(logLine);
            writer.newLine();
        } catch (IOException ioEx) {
            System.out.println("Warning: Could not write to error log: " + ioEx.getMessage());
        }
    }
}
