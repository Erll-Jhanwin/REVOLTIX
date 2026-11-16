package com.revolt;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;


import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.Toast;
import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.database.FirebaseDatabase;
import java.util.HashMap;

public class MainActivity extends AppCompatActivity {

    Button btnLogin;
    FirebaseAuth mAuth;
    FirebaseDatabase database;
    GoogleSignInClient mGoogleSigninClient;
    int RC_SIGN_IN = 20;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnLogin = findViewById(R.id.btnLogin);

        mAuth = FirebaseAuth.getInstance();
        database = FirebaseDatabase.getInstance();
        FirebaseUser currentUser = mAuth.getCurrentUser();

        int generatedClientIdResource = getResources().getIdentifier(
                "default_web_client_id", "string", getPackageName());
        if (generatedClientIdResource != 0) {
            String webClientId = getString(generatedClientIdResource);
            GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(webClientId)
                    .requestEmail()
                    .build();
            mGoogleSigninClient = GoogleSignIn.getClient(this, gso);
            btnLogin.setOnClickListener(v -> googleSignIn());
        } else {
            btnLogin.setOnClickListener(v -> Toast.makeText(this,
                    "Google sign-in is not configured for this Firebase project. Add the app SHA-1, enable Google sign-in, then replace google-services.json.",
                    Toast.LENGTH_LONG).show());
        }

        if (currentUser != null) {
            // User is already logged in, navigate to the next activity
            navigateToNextActivity(currentUser);
        }

    }



    private void navigateToNextActivity(FirebaseUser user) {

        Intent second = new Intent(getApplicationContext(), Menu.class);
//        Toast.makeText(MainActivity.this, user.getUid(), Toast.LENGTH_SHORT).show();
        second.putExtra("id", user.getUid().toString());
        second.putExtra("link", user.getPhotoUrl() == null ? null : user.getPhotoUrl().toString());
        second.putExtra("name", user.getDisplayName());
        second.putExtra("email", user.getEmail());
        Toast.makeText(MainActivity.this, "Success", Toast.LENGTH_SHORT).show();
        startActivity(second);
        finish();

    }



    private void googleSignIn(){
        if (mGoogleSigninClient == null) {
            return;
        }
        Intent intent = mGoogleSigninClient.getSignInIntent();
        startActivityForResult(intent,RC_SIGN_IN);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);



        if (requestCode == RC_SIGN_IN) {
            if (data != null) {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(data);
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    firebaseAuth(account.getIdToken());
                } catch (ApiException e) {
                    Log.e("GoogleSignIn", "Google sign-in failed with status " + e.getStatusCode(), e);
                    String message;
                    switch (e.getStatusCode()) {
                        case 7:
                            message = "Google sign-in could not connect. Check your internet connection.";
                            break;
                        case 10:
                            message = "Google sign-in configuration mismatch. Check the Firebase SHA-1 and OAuth client.";
                            break;
                        case 12500:
                            message = "Google sign-in failed. Check the Firebase Google provider, support email, and SHA-1.";
                            break;
                        case 12501:
                            message = "Google sign-in was cancelled.";
                            break;
                        default:
                            message = "Google sign-in failed: " + GoogleSignInStatusCodes.getStatusCodeString(e.getStatusCode());
                            break;
                    }
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Log.e("GoogleSignIn", "Unexpected error while handling Google sign-in", e);
                    Toast.makeText(MainActivity.this, "Unable to complete Google sign-in. Check the app configuration and internet connection.", Toast.LENGTH_LONG).show();
                }
            } else {
                Toast.makeText(MainActivity.this, "Intent data is null", Toast.LENGTH_SHORT).show();
            }
        }

    }

    private void firebaseAuth(String idToken) {

        AuthCredential credential = GoogleAuthProvider.getCredential(idToken,null);
        mAuth.signInWithCredential(credential)
                .addOnCompleteListener(new OnCompleteListener<AuthResult>() {
                    @Override
                    public void onComplete(@NonNull Task<AuthResult> task) {

                        if(task.isSuccessful()){

                            FirebaseUser user = mAuth.getCurrentUser();

                            if (user == null) {
                                Toast.makeText(MainActivity.this, "Sign-in completed without a user profile.", Toast.LENGTH_SHORT).show();
                                return;
                            }
                            HashMap<String,Object> map = new HashMap<>();
                            map.put("id", user.getUid());
                            map.put("name", user.getDisplayName());
                            map.put("profile", user.getPhotoUrl() == null ? null : user.getPhotoUrl().toString());
                            map.put("email", user.getEmail());
                            map.values().removeIf(value -> value == null);

                            com.google.firebase.database.DatabaseReference userRef = database.getReference("users").child(user.getUid());
                            userRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                                    if (!snapshot.hasChild("score")) map.put("score", 0);
                                    if (!snapshot.hasChild("scoreMedium")) map.put("scoreMedium", 0);
                                    if (!snapshot.hasChild("scoreHard")) map.put("scoreHard", 0);
                                    userRef.updateChildren(map).addOnCompleteListener(profileTask -> {
                                        if (!profileTask.isSuccessful()) {
                                            Toast.makeText(MainActivity.this, "Could not save your profile.", Toast.LENGTH_SHORT).show();
                                            return;
                                        }
                                        Intent second = new Intent(MainActivity.this, Menu.class);
                                        second.putExtra("id", user.getUid());
                                        second.putExtra("link", user.getPhotoUrl() == null ? null : user.getPhotoUrl().toString());
                                        second.putExtra("name", user.getDisplayName());
                                        second.putExtra("email", user.getEmail());
                                        startActivity(second);
                                        finish();
                                    });
                                }

                                @Override
                                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                                    Toast.makeText(MainActivity.this, "Could not load your profile.", Toast.LENGTH_SHORT).show();
                                }
                            });

                        }else{
                            Log.e("GoogleSignIn", "Firebase credential sign-in failed", task.getException());
                            Toast.makeText(MainActivity.this, "Firebase sign-in failed. Check that Google sign-in is enabled for this Firebase project.", Toast.LENGTH_LONG).show();
                        }

                    }
                });
    }

}
